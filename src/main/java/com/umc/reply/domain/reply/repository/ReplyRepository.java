package com.umc.reply.domain.reply.repository;

import com.umc.reply.domain.reply.entity.Reply;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReplyRepository
        extends JpaRepository<Reply, Long>, JpaSpecificationExecutor<Reply> {

    /** 재시도인지 비교할 때 원인도 필요하므로 함께 읽는다. */
    @EntityGraph(attributePaths = "causes")
    Optional<Reply> findByStoreIdAndRequestKey(long storeId, UUID requestKey);

    @EntityGraph(attributePaths = "causes")
    Optional<Reply> findByIdAndStoreId(long id, long storeId);

    /** 리뷰와 함께 저장한 답글을 최신순으로 찾는다. */
    @EntityGraph(attributePaths = "causes")
    @Query(
            """
            select r from Reply r
            where r.storeId = :storeId and r.createdAt >= :from and r.createdAt < :to
              and r.review is not null
            order by r.createdAt desc, r.id desc
            """)
    List<Reply> findReviewed(long storeId, Instant from, Instant to);

    @Query(
            """
            select distinct r.storeId from Reply r
            where r.createdAt >= :from and r.createdAt < :to and r.review is not null
            order by r.storeId
            """)
    List<Long> findReviewedStoreIds(Instant from, Instant to);

    /** 남아 있는 답글을 트랜잭션이 끝날 때까지 지우지 못하게 한다. 지우는 중인 답글은 기다리지 않고 뺀다. */
    @Query(
            value = "SELECT id FROM reply WHERE id IN (:ids) FOR KEY SHARE SKIP LOCKED",
            nativeQuery = true)
    List<Long> lockAll(Collection<Long> ids);

    /** 이 상황인 답글에 붙은 원인마다 건수를 센다. 나머지 조건은 {@link ReplySpecification#searched}와 같다. */
    @Query(
            """
            select c as cause, count(c) as count
            from Reply r join r.causes c
            where r.storeId = :storeId and r.createdAt >= :from and r.createdAt < :to
              and (lower(r.review) like :keywordPattern escape '!'
                   or lower(function('normalize', r.content)) like :keywordPattern escape '!')
              and r.situation in :situations
            group by c
            """)
    List<ReplyCauseCount> countCauses(
            long storeId,
            Instant from,
            Instant to,
            String keywordPattern,
            Collection<ReviewSituation> situations);

    /** 지운 답글의 저장 시각을 돌려준다. 원인과 분석값은 DB가 함께 지운다. */
    @Query(
            value =
                    """
                    DELETE FROM reply WHERE id = :id AND store_id = :storeId
                    RETURNING created_at
                    """,
            nativeQuery = true)
    Optional<Instant> deleteByIdAndStoreId(long id, long storeId);

    /** 지운 답글마다 저장 시각을 돌려준다. */
    @Query(
            value =
                    """
                    DELETE FROM reply
                    WHERE store_id = :storeId AND created_at >= :from AND created_at < :to
                    RETURNING created_at
                    """,
            nativeQuery = true)
    List<Instant> deleteAllByPeriod(long storeId, Instant from, Instant to);

    /** 같은 키가 이미 있으면 0이다. 같은 키를 저장하는 중인 요청이 있으면 끝날 때까지 기다린다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO reply (store_id, generation_id, request_key, review, content,
                                       rating, situation, urgent, created_at)
                    VALUES (:storeId, :generationId, :requestKey, :review, :content,
                            :rating, :situation, :urgent, :now)
                    ON CONFLICT (store_id, request_key) DO NOTHING
                    """,
            nativeQuery = true)
    int insertIfAbsent(
            long storeId,
            long generationId,
            UUID requestKey,
            String review,
            String content,
            Short rating,
            String situation,
            boolean urgent,
            Instant now);
}
