package com.umc.reply.domain.usage.repository;

import com.umc.reply.domain.usage.entity.MonthlyUsage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MonthlyUsageRepository extends JpaRepository<MonthlyUsage, Long> {

    Optional<MonthlyUsage> findByMemberIdAndYearMonth(long memberId, String yearMonth);

    /** 이번 달 첫 요청이 동시에 와도 한 줄만 만든다. 없는 회원이면 만들지 않는다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO monthly_usage (member_id, year_month)
                    SELECT id, :yearMonth FROM member WHERE id = :memberId
                    ON CONFLICT (member_id, year_month) DO NOTHING
                    """,
            nativeQuery = true)
    void insertIfAbsent(long memberId, String yearMonth);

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
