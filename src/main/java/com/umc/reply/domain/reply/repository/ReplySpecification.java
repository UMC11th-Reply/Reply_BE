package com.umc.reply.domain.reply.repository;

import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.enums.ReplyFilter;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.global.pagination.TimeCursor;
import java.time.Instant;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

/** 답글 목록을 찾는 조건. 고르지 않은 조건은 모든 답글에 맞는다. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReplySpecification {

    /** 가게, 기간, 검색어. {@link ReplyRepository#countCauses}도 같은 조건을 쓴다. */
    public static Specification<Reply> searched(
            long storeId, Instant from, Instant to, String keywordPattern) {
        return (reply, query, builder) ->
                builder.and(
                        builder.equal(reply.get("storeId"), storeId),
                        builder.greaterThanOrEqualTo(reply.get("createdAt"), from),
                        builder.lessThan(reply.get("createdAt"), to),
                        builder.or(
                                builder.like(
                                        builder.lower(reply.get("review")), keywordPattern, '!'),
                                // 답글은 앱이 보낸 대로 저장하므로 자모가 나뉘어 있으면 합쳐서 비교한다.
                                builder.like(
                                        builder.lower(
                                                builder.function(
                                                        "normalize",
                                                        String.class,
                                                        reply.get("content"))),
                                        keywordPattern,
                                        '!')));
    }

    /** 고른 필터 중 하나라도 맞는 답글. */
    public static Specification<Reply> matchesAny(List<ReplyFilter> filters) {
        if (filters.isEmpty()) {
            return Specification.unrestricted();
        }
        return Specification.anyOf(filters.stream().map(ReplySpecification::matches).toList());
    }

    public static Specification<Reply> hasCause(ReviewCause cause) {
        if (cause == null) {
            return Specification.unrestricted();
        }
        return (reply, query, builder) -> builder.isMember(cause, reply.get("causes"));
    }

    /** 커서가 가리키는 답글보다 뒤에 나오는 답글. 최신순이고 시각이 같으면 번호가 큰 답글이 먼저다. */
    public static Specification<Reply> after(TimeCursor cursor) {
        return (reply, query, builder) ->
                builder.or(
                        builder.lessThan(reply.get("createdAt"), cursor.time()),
                        builder.and(
                                builder.equal(reply.get("createdAt"), cursor.time()),
                                builder.lessThan(reply.get("id"), cursor.id())));
    }

    private static Specification<Reply> matches(ReplyFilter filter) {
        return (reply, query, builder) ->
                filter == ReplyFilter.URGENT
                        ? builder.isTrue(reply.get("urgent"))
                        : builder.equal(reply.get("situation"), filter.getSituation());
    }
}
