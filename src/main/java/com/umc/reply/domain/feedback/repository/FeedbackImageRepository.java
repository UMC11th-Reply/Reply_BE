package com.umc.reply.domain.feedback.repository;

import com.umc.reply.domain.feedback.entity.FeedbackImage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FeedbackImageRepository extends JpaRepository<FeedbackImage, Long> {

    List<FeedbackImage> findByFeedbackIdOrderByPosition(long feedbackId);

    Optional<FeedbackImage> findByFeedbackIdAndPosition(long feedbackId, short position);

    /** 다른 문의에 이미 쓴 사진이면 0을 돌려준다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO feedback_image (feedback_id, position, object_key)
                    VALUES (:feedbackId, :position, :objectKey)
                    ON CONFLICT (object_key) DO NOTHING
                    """,
            nativeQuery = true)
    int insertIfAbsent(long feedbackId, int position, String objectKey);
}
