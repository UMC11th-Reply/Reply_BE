package com.umc.reply.domain.usage.repository;

import com.umc.reply.domain.usage.entity.MonthlyUsage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MonthlyUsageRepository extends JpaRepository<MonthlyUsage, Long> {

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

    /** 조회 중에 차감돼도 합계가 맞도록 한 번에 읽는다. 한국 날짜별로 세고, 실패해서 돌려준 횟수는 뺀다. */
    @Query(
            value =
                    """
                    SELECT u.base_count AS "baseCount", u.ad_count AS "adCount",
                           u.used_count AS "usedCount",
                           CAST(h.created_at AT TIME ZONE 'Asia/Seoul' AS date) AS "date",
                           count(h.id) AS "count"
                    FROM monthly_usage u
                    LEFT JOIN usage_history h
                      ON h.monthly_usage_id = u.id AND h.status <> 'CANCELED'
                    WHERE u.member_id = :memberId AND u.year_month = :yearMonth
                    GROUP BY u.id, "date"
                    ORDER BY "date"
                    """,
            nativeQuery = true)
    List<UsageByDate> findByDate(long memberId, String yearMonth);
}
