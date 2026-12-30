package com.umc.reply.domain.usage.repository;

import com.umc.reply.domain.usage.entity.UsageHistory;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UsageHistoryRepository extends JpaRepository<UsageHistory, Long> {

    @Query("select h.monthlyUsageId from UsageHistory h where h.generationId = :generationId")
    Optional<Long> findMonthlyUsageId(long generationId);

    /** 같은 리뷰로 이번 달에 이미 차감한 생성이 있는지. 같은 리뷰인지는 입력 글 해시로 본다. */
    @Query(
            value =
                    """
                    SELECT EXISTS (
                      SELECT 1
                      FROM usage_history h
                      JOIN generation charged ON charged.id = h.generation_id
                      JOIN generation requested ON requested.id = :generationId
                      WHERE h.monthly_usage_id = :monthlyUsageId
                        AND h.status = 'CONFIRMED'
                        AND charged.id <> requested.id
                        AND charged.input_hash = requested.input_hash
                    )
                    """,
            nativeQuery = true)
    boolean existsChargedForSameReview(long monthlyUsageId, long generationId);

    /** 횟수를 잡는다. 이미 잡았거나 확정한 생성이면 0, 돌려줬던 생성이면 다시 잡는다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO usage_history (monthly_usage_id, generation_id, status, created_at)
                    VALUES (:monthlyUsageId, :generationId, 'RESERVED', :now)
                    ON CONFLICT (generation_id) DO UPDATE
                    SET monthly_usage_id = EXCLUDED.monthly_usage_id,
                        status = EXCLUDED.status,
                        created_at = EXCLUDED.created_at
                    WHERE usage_history.status = 'CANCELED'
                    """,
            nativeQuery = true)
    int reserve(long monthlyUsageId, long generationId, Instant now);

    /** 그 달에 잡아 둔 횟수만 바꾼다. 이미 확정했거나 돌려줬거나 다른 달에 다시 잡았으면 0이다. */
    @Modifying
    @Query(
            value =
                    """
                    UPDATE usage_history SET status = :status
                    WHERE generation_id = :generationId
                      AND monthly_usage_id = :monthlyUsageId
                      AND status = 'RESERVED'
                    """,
            nativeQuery = true)
    int finish(long monthlyUsageId, long generationId, String status);

    /** 관리자 화면의 '오늘 생성된 답글'. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO daily_reply_count (reply_date, reply_count) VALUES (:date, 1)
                    ON CONFLICT (reply_date) DO UPDATE
                    SET reply_count = daily_reply_count.reply_count + 1
                    """,
            nativeQuery = true)
    void increaseDailyReplyCount(LocalDate date);

    /** 한국 날짜별로 센다. 실패해서 돌려준 횟수는 뺀다. */
    @Query(
            value =
                    """
                    SELECT CAST(created_at AT TIME ZONE 'Asia/Seoul' AS date) AS "date",
                           count(*) AS "count"
                    FROM usage_history
                    WHERE monthly_usage_id = :monthlyUsageId AND status <> 'CANCELED'
                    GROUP BY 1
                    ORDER BY 1
                    """,
            nativeQuery = true)
    List<DailyUsageCount> countByDate(long monthlyUsageId);
}
