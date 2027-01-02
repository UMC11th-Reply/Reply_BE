package com.umc.reply.domain.usage.repository;

import com.umc.reply.domain.usage.entity.MonthlyUsage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** 횟수는 읽고 더해서 저장하지 않고 DB에서 바로 바꾼다. */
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

    @Query(
            value =
                    """
                    SELECT id FROM monthly_usage
                    WHERE member_id = :memberId AND year_month = :yearMonth
                    FOR UPDATE
                    """,
            nativeQuery = true)
    Optional<Long> lockByMember(long memberId, String yearMonth);

    @Query(value = "SELECT id FROM monthly_usage WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Long> lockById(long id);

    /** 남은 횟수가 없으면 바꾸지 않고 0이다. */
    @Modifying
    @Query(
            value =
                    """
                    UPDATE monthly_usage SET used_count = used_count + 1
                    WHERE id = :id AND used_count < base_count + ad_count
                    """,
            nativeQuery = true)
    int use(long id);

    @Modifying
    @Query(
            value = "UPDATE monthly_usage SET used_count = used_count - 1 WHERE id = :id",
            nativeQuery = true)
    void giveBack(long id);

    @Modifying
    @Query(
            value = "UPDATE monthly_usage SET ad_count = ad_count + :amount WHERE id = :id",
            nativeQuery = true)
    void addAdCount(long id, int amount);

    @Modifying
    @Query(
            value =
                    """
                    UPDATE monthly_usage SET used_count = :usedCount, ad_count = :adCount
                    WHERE id = :id
                    """,
            nativeQuery = true)
    void carryOver(long id, int usedCount, int adCount);

    /** 그 달의 줄일 때만 회원 번호를 돌려준다. */
    @Query("select m.memberId from MonthlyUsage m where m.id = :id and m.yearMonth = :yearMonth")
    Optional<Long> findMemberId(long id, String yearMonth);

    @Query(
            value = "SELECT base_count + ad_count - used_count FROM monthly_usage WHERE id = :id",
            nativeQuery = true)
    int getRemainingCount(long id);

    /** 확정한 횟수만 뺀 남은 횟수. 이어받은 횟수는 내역이 없어, 쓴 횟수에서 잡아 둔 횟수를 빼서 센다. */
    @Query(
            value =
                    """
                    SELECT u.base_count + u.ad_count - u.used_count
                           + (SELECT count(*) FROM usage_history h
                              WHERE h.monthly_usage_id = u.id AND h.status = 'RESERVED')
                    FROM monthly_usage u
                    WHERE u.id = :id
                    """,
            nativeQuery = true)
    int getRemainingCountAfterConfirmed(long id);

    /** 이 시각 전에 가입한 회원. */
    @Query(value = "SELECT id FROM member WHERE created_at < :before", nativeQuery = true)
    List<Long> findMemberIdsJoinedBefore(Instant before);

    /** 저장한 보상 번호를 돌려준다. 이미 준 보상이면 저장하지 않고 비어 있다. */
    @Query(
            value =
                    """
                    INSERT INTO ad_reward (monthly_usage_id, transaction_id, amount, rewarded_at)
                    VALUES (:id, :transactionId, :amount, :now)
                    ON CONFLICT (transaction_id) DO NOTHING
                    RETURNING id
                    """,
            nativeQuery = true)
    Optional<Long> insertAdReward(long id, String transactionId, int amount, Instant now);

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
