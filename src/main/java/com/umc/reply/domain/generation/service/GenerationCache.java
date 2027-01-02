package com.umc.reply.domain.generation.service;

import com.umc.reply.domain.generation.dto.response.GenerationResponses.Candidate;
import com.umc.reply.domain.generation.dto.response.GenerationResponses.Generated;
import com.umc.reply.domain.generation.exception.GenerationErrorCode;
import com.umc.reply.domain.generation.port.ReplyModel.*;
import com.umc.reply.global.exception.BusinessException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class GenerationCache {
    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    // 생성 ID와 잔여 횟수는 매 요청마다 원장에서 결정한다.
    record Reply(
            Situation situation,
            boolean situationUncertain,
            List<Cause> causes,
            List<Urgency> urgentReasons,
            List<Candidate> candidates) {
        Generated response(long id, int remaining) {
            return new Generated(
                    id,
                    situation,
                    situationUncertain,
                    causes,
                    !urgentReasons.isEmpty(),
                    urgentReasons,
                    candidates,
                    remaining);
        }
    }

    // 원장의 회원 잠금 안에서 같은 조건의 외부 호출을 한 건만 허용한다.
    Reply claim(
            long memberId, GenerationInput request, GenerationContext.Context context, UUID token) {
        String hash = request.cacheHash(memberId, mapper.writeValueAsString(context));
        int claimed =
                jdbc.sql(
                                """
                                INSERT INTO generation_cache(member_id,context_hash,attempt_id) VALUES (?,?,?)
                                ON CONFLICT (member_id,context_hash) DO UPDATE
                                    SET attempt_id=excluded.attempt_id, result=NULL, expires_at=NULL
                                    WHERE generation_cache.expires_at <= now()
                                """)
                        .params(memberId, hash, token)
                        .update();
        if (claimed == 1) return null;
        return jdbc.sql(
                        """
                        SELECT result::text FROM generation_cache
                        WHERE member_id=? AND context_hash=? AND expires_at > now()
                        """)
                .params(memberId, hash)
                .query(String.class)
                .optional()
                .map(json -> mapper.readValue(json, Reply.class))
                .orElseThrow(() -> new BusinessException(GenerationErrorCode.IN_PROGRESS));
    }

    void complete(UUID token, Reply reply) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE generation_cache SET result=CAST(? AS jsonb), expires_at=now()+interval '24 hours',
                                    attempt_id=NULL WHERE attempt_id=?
                                """)
                        .params(mapper.writeValueAsString(reply), token)
                        .update();
        if (updated != 1) throw new BusinessException(GenerationErrorCode.TIMEOUT);
    }

    void cancel(UUID token) {
        jdbc.sql("DELETE FROM generation_cache WHERE attempt_id=?").param(token).update();
    }

    void purgeExpired() {
        jdbc.sql("DELETE FROM generation_cache WHERE expires_at <= now()").update();
    }
}
