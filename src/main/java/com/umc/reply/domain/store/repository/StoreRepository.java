package com.umc.reply.domain.store.repository;

import com.umc.reply.domain.store.entity.Store;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface StoreRepository extends JpaRepository<Store, Long> {

    Optional<Store> findByMemberId(long memberId);

    @Query("select s.id from Store s where s.memberId = :memberId")
    Optional<Long> findIdByMemberId(long memberId);

    /** 같은 가게를 동시에 고치면 한 요청씩 차례로 처리한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Store> findWithLockByMemberId(long memberId);
}
