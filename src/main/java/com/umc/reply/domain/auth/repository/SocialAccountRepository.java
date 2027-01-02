package com.umc.reply.domain.auth.repository;

import com.umc.reply.domain.auth.entity.SocialAccount;
import com.umc.reply.domain.auth.enums.SocialProvider;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, Long> {

    Optional<SocialAccount> findByProviderAndProviderUserId(
            SocialProvider provider, String providerUserId);

    Optional<SocialAccount> findByMemberId(long memberId);

    /** 같은 소셜 계정의 로그인을 트랜잭션이 끝날 때까지 차례로 처리한다. */
    @Query(
            value = "SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(:identity, 0))",
            nativeQuery = true)
    int lock(String identity);
}
