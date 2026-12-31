package com.umc.reply.domain.report.repository;

import com.umc.reply.domain.report.entity.MonthlyReport;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MonthlyReportRepository extends JpaRepository<MonthlyReport, Long> {

    List<MonthlyReport> findAllByStoreIdAndPublishedAtIsNotNullOrderByYearMonthDesc(long storeId);

    Optional<MonthlyReport> findByStoreIdAndYearMonthAndPublishedAtIsNotNull(
            long storeId, String yearMonth);

    boolean existsByStoreIdAndYearMonthAndPublishedAtIsNotNull(long storeId, String yearMonth);

    /** 문구를 만들어야 하는 리포트. 아직 발행하지 않은 리포트도 있다. */
    List<MonthlyReport> findAllByNeedsRefreshTrueOrderById();

    /** 다른 서버가 먼저 문구를 만들었으면 비어 있다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MonthlyReport r where r.id = :id and r.needsRefresh = true")
    Optional<MonthlyReport> findPendingForUpdate(long id);

    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO monthly_report (store_id, year_month, needs_refresh)
                    SELECT store_id, :yearMonth, true
                    FROM unnest(CAST(:storeIds AS bigint[])) AS store_id
                    ON CONFLICT (store_id, year_month) DO NOTHING
                    """,
            nativeQuery = true)
    void insertAllIfAbsent(Long[] storeIds, String yearMonth);

    /** 이미 읽었으면 처음 읽은 시각을 그대로 둔다. 발행한 리포트가 없으면 0이다. */
    @Modifying
    @Query(
            """
            update MonthlyReport r set r.readAt = coalesce(r.readAt, :now)
            where r.storeId = :storeId and r.yearMonth = :yearMonth and r.publishedAt is not null
            """)
    int markRead(long storeId, String yearMonth, Instant now);

    /** 문구를 비우고 다시 만들게 한다. 도착 시각과 읽은 시각은 바꾸지 않는다. */
    @Modifying
    @Query(
            """
            update MonthlyReport r
            set r.summary = null, r.improvement = null, r.needsRefresh = true
            where r.storeId = :storeId and r.yearMonth in :yearMonths
            """)
    void requestRefresh(long storeId, Collection<String> yearMonths);
}
