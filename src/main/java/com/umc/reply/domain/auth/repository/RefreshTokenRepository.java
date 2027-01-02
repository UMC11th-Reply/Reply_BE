package com.umc.reply.domain.auth.repository;

import com.umc.reply.domain.auth.entity.RefreshToken;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** 탈퇴처럼 회원을 토큰보다 먼저 잠근다. 순서가 다르면 둘이 서로 기다리다 하나가 실패한다. */
    @Query(
            value =
                    """
                    SELECT m.id FROM member m JOIN refresh_token r ON r.member_id = m.id
                    WHERE r.token_hash = :tokenHash
                    FOR KEY SHARE OF m
                    """,
            nativeQuery = true)
    Optional<Long> lockMember(String tokenHash);

    /** 유효한 토큰을 지우고 회원 번호를 돌려준다. 같은 토큰이 동시에 오면 한 요청만 값을 받는다. */
    @Query(
            value =
                    """
                    DELETE FROM refresh_token WHERE token_hash = :tokenHash AND expires_at > :now
                    RETURNING member_id
                    """,
            nativeQuery = true)
    Optional<Long> use(String tokenHash, Instant now);

    @Modifying
    @Query("delete from RefreshToken r where r.memberId = :memberId and r.tokenHash = :tokenHash")
    void deleteByMemberIdAndTokenHash(long memberId, String tokenHash);
}
