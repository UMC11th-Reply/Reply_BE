package com.umc.reply.domain.report.repository;

import com.umc.reply.domain.report.entity.MonthlyReport;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MonthlyReportRepository extends JpaRepository<MonthlyReport, Long> {

    List<MonthlyReport> findAllByStoreIdAndPublishedAtIsNotNullOrderByYearMonthDesc(long storeId);

    Optional<MonthlyReport> findByStoreIdAndYearMonthAndPublishedAtIsNotNull(
            long storeId, String yearMonth);

    boolean existsByStoreIdAndYearMonthAndPublishedAtIsNotNull(long storeId, String yearMonth);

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
