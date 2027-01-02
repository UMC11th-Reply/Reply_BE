package com.umc.reply.domain.store.repository;

import com.umc.reply.domain.store.entity.StoreNotice;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StoreNoticeRepository extends JpaRepository<StoreNotice, Long> {

    List<StoreNotice> findByStoreIdOrderBySortOrderAscIdAsc(long storeId);

    /** 이날 끝난 공지. 답글에 공지를 넣지 않는 가게는 뺀다. */
    @Query(
            """
            select n.id as noticeId, n.content as content, s.memberId as memberId
            from StoreNotice n join Store s on s.id = n.storeId
            where n.endDate = :endDate and s.noticeEnabled
            """)
    List<ExpiredNotice> findExpired(LocalDate endDate);
}
