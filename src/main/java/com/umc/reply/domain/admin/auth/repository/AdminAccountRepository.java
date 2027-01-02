package com.umc.reply.domain.admin.auth.repository;

import com.umc.reply.domain.admin.auth.entity.AdminAccount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, Long> {

    Optional<AdminAccount> findByLoginId(String loginId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AdminAccount> findWithLockByLoginId(String loginId);
}
