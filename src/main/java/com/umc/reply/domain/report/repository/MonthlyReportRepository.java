package com.umc.reply.domain.report.repository;

import com.umc.reply.domain.report.entity.MonthlyReport;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MonthlyReportRepository extends JpaRepository<MonthlyReport, Long> {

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
