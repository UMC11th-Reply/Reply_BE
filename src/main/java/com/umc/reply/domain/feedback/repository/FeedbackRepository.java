package com.umc.reply.domain.feedback.repository;

import com.umc.reply.domain.feedback.entity.Feedback;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    Optional<Feedback> findByMemberIdAndRequestKey(long memberId, UUID requestKey);

    Slice<Feedback> findAllBy(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Feedback> findWithLockById(long id);

    /** 같은 요청이 동시에 와도 한 줄만 만든다. 이미 있거나 없는 회원이면 0을 돌려준다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO feedback
                        (member_id, request_key, type, title, content, reproduction, reason,
                         app_version, device, created_at)
                    SELECT id, :requestKey, :type, :title, :content, :reproduction, :reason,
                           :appVersion, :device, :now
                    FROM member WHERE id = :memberId
                    ON CONFLICT (member_id, request_key) DO NOTHING
                    """,
            nativeQuery = true)
    int insertIfAbsent(
            long memberId,
            UUID requestKey,
            String type,
            String title,
            String content,
            String reproduction,
            String reason,
            String appVersion,
            String device,
            Instant now);
}
