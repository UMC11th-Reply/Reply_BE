package com.umc.reply.domain.generation.service;

import static com.umc.reply.domain.generation.exception.GenerationErrorCode.*;

import com.umc.reply.domain.usage.service.command.UsageCommandService;
import com.umc.reply.domain.usage.service.query.UsageQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GenerationLedger {
    private final GenerationCache cache;
    private final JdbcClient jdbc;
    private final UsageCommandService charges;
    private final UsageQueryService usage;

    record Attempt(long id, UUID token, long memberId, boolean reserved) {}

    record Started(Attempt attempt, GenerationCache.Reply cached) {}

    private record Original(long id, String hash) {}

    private record Entry(
            String type, String status, String hash, UUID token, String originalRequestHash) {}

    @Transactional
    public Started begin(long memberId, GenerationInput input, GenerationContext.Context context) {
        jdbc.sql("SELECT id FROM member WHERE id=? FOR UPDATE")
                .param(memberId)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        Original existing =
                input.key() == null
                        ? null
                        : jdbc.sql(
                                        """
                                        SELECT generation_id,request_hash FROM generation_request WHERE member_id=? AND request_key=?
                                        """)
                                .params(memberId, input.key())
                                .query((r, i) -> new Original(r.getLong(1), r.getString(2)))
                                .optional()
                                .orElse(null);
        if (existing != null && !existing.hash().equals(input.requestHash(memberId)))
            throw new BusinessException(DUPLICATE);
        Long id = existing == null ? input.source() : Long.valueOf(existing.id());
        if (id == null) {
            id =
                    jdbc.sql(
                                    """
                                    INSERT INTO generation (member_id,request_key,type,status,input_hash)
                                    VALUES (?,?,?,'REQUESTED',?) RETURNING id
                                    """)
                            .params(
                                    memberId,
                                    input.key(),
                                    input.polishing() ? "POLISH" : "REVIEW",
                                    input.inputHash(memberId))
                            .query(Long.class)
                            .single();
        }
        Entry entry =
                jdbc.sql(
                                """
                                SELECT g.type, g.status, g.input_hash, g.attempt_id, first_request.request_hash
                                FROM generation g
                                LEFT JOIN generation_request first_request
                                  ON first_request.member_id = g.member_id AND first_request.request_key = g.request_key
                                 AND first_request.generation_id = g.id
                                WHERE g.id=? AND g.member_id=? FOR UPDATE OF g
                                """)
                        .params(id, memberId)
                        .query((r, i) ->
                                new Entry(
                                        r.getString(1),
                                        r.getString(2),
                                        r.getString(3),
                                        r.getObject(4, UUID.class),
                                        r.getString(5)))
                        .optional()
                        .orElseThrow(() -> new BusinessException(NOT_FOUND));
        if (entry.token() != null) throw new BusinessException(IN_PROGRESS);
        boolean paidAttempt = !"SUCCEEDED".equals(entry.status());
        if (input.source() != null) {
            if (paidAttempt) throw new BusinessException(NOT_FOUND);
            if (!entry.hash().equals(input.inputHash(memberId)))
                throw new BusinessException(MISMATCH);
            if (entry.type().equals("REVIEW")
                    && input.polishing()
                    && hasDifferentDraft(memberId, id, input.requestHash(memberId)))
                throw new BusinessException(MISMATCH);
            if (entry.type().equals("POLISH")
                    && (!input.polishing()
                            || !input.originalPolishHash(memberId)
                                    .equals(entry.originalRequestHash())))
                throw new BusinessException(MISMATCH);
        }
        if (existing == null && input.key() != null) {
            jdbc.sql(
                            "INSERT INTO generation_request(member_id,request_key,request_hash,generation_id) VALUES (?,?,?,?)")
                    .params(memberId, input.key(), input.requestHash(memberId), id)
                    .update();
        }
        UUID token = UUID.randomUUID();
        var cached = cache.claim(memberId, input, context, token);
        jdbc.sql(
                        """
                        UPDATE generation SET attempt_id=?, updated_at=now(),error_code=NULL,
                        status=CASE WHEN status='SUCCEEDED' THEN status ELSE 'REQUESTED' END WHERE id=?
                        """)
                .params(token, id)
                .update();
        if (paidAttempt) charges.reserve(memberId, id);
        return new Started(new Attempt(id, token, memberId, paidAttempt), cached);
    }

    // REVIEW에서 최초 생성 키 외에 키를 기록하는 요청은 다듬기뿐이다. 재생성에는 키가 없다.
    // 회원과 생성 행을 잠근 상태에서 첫 다듬기 요청의 해시(생성 ID, 리뷰, 초안)를 재사용한다.
    private boolean hasDifferentDraft(long memberId, long id, String requestHash) {
        return jdbc.sql(
                        """
                        SELECT EXISTS (
                            SELECT 1 FROM generation_request r
                            JOIN generation g ON g.id = r.generation_id
                            WHERE r.member_id = ? AND r.generation_id = ?
                              AND r.request_key <> g.request_key AND r.request_hash <> ?
                        )
                        """)
                .params(memberId, id, requestHash)
                .query(Boolean.class)
                .single();
    }

    static void checkDeadline(long started) {
        if (System.nanoTime() - started >= TimeUnit.SECONDS.toNanos(10))
            throw new BusinessException(TIMEOUT);
    }

    @Transactional
    public int succeed(Started request, GenerationCache.Reply reply, long started) {
        Attempt a = request.attempt();
        int updated =
                jdbc.sql(
                                """
                                UPDATE generation SET status='SUCCEEDED',attempt_id=NULL,updated_at=now()
                                WHERE id=? AND attempt_id=?
                                """)
                        .params(a.id(), a.token())
                        .update();
        if (updated != 1) throw new BusinessException(TIMEOUT);
        checkDeadline(started);
        if (request.cached() == null) cache.complete(a.token(), reply);
        if (a.reserved()) charges.confirm(a.id());
        int remaining = usage.getMyUsage(a.memberId()).remainingCount();
        // 잠금 대기 중 키보드 제한을 넘기면 확정까지 롤백하고 호출자가 예약을 취소한다.
        checkDeadline(started);
        return remaining;
    }

    @Transactional
    public void fail(Attempt a, String code) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE generation SET attempt_id=NULL,updated_at=now(),
                                  status=CASE WHEN status='SUCCEEDED' THEN status ELSE 'FAILED' END,
                                  error_code=CASE WHEN status='SUCCEEDED' THEN NULL ELSE ? END
                                WHERE id=? AND attempt_id=?
                                """)
                        .params(code, a.id(), a.token())
                        .update();
        if (updated == 1) {
            cache.cancel(a.token());
            if (a.reserved()) charges.cancel(a.id());
        }
    }

    @Transactional
    public void recover() {
        var expired =
                jdbc.sql(
                                """
                                SELECT id,attempt_id,member_id,status FROM generation
                                WHERE attempt_id IS NOT NULL AND updated_at < now()-interval '1 minute'
                                ORDER BY updated_at LIMIT 50 FOR UPDATE SKIP LOCKED
                                """)
                        .query((r, i) ->
                                new Attempt(
                                        r.getLong(1),
                                        r.getObject(2, UUID.class),
                                        r.getLong(3),
                                        !"SUCCEEDED".equals(r.getString(4))))
                        .list();
        for (Attempt a : expired) fail(a, TIMEOUT.getCode());
        cache.purgeExpired();
    }
}
