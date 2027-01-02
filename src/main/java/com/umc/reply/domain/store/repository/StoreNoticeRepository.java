package com.umc.reply.domain.store.repository;

import com.umc.reply.domain.store.entity.StoreNotice;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreNoticeRepository extends JpaRepository<StoreNotice, Long> {

    List<StoreNotice> findByStoreIdOrderBySortOrderAscIdAsc(long storeId);
}
