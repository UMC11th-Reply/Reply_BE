package com.umc.reply.domain.reply.repository;

import com.umc.reply.domain.reply.entity.Reply;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReplyRepository extends JpaRepository<Reply, Long> {

    /** 재시도인지 비교할 때 원인도 필요하므로 함께 읽는다. */
    @EntityGraph(attributePaths = "causes")
    Optional<Reply> findByStoreIdAndRequestKey(long storeId, UUID requestKey);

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
