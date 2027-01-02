package com.umc.reply.domain.notification.repository;

import com.umc.reply.domain.notification.entity.DeviceToken;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    /** 이미 있는 토큰이면 회원과 등록 시각을 바꾼다. 없는 회원이면 저장하지 않고 빈 값을 돌려준다. */
    @Query(
            value =
                    """
                    INSERT INTO device_token (member_id, token, updated_at)
                    SELECT id, :token, :now FROM member WHERE id = :memberId
                    ON CONFLICT (token) DO UPDATE
                    SET member_id = EXCLUDED.member_id, updated_at = EXCLUDED.updated_at
                    RETURNING *
                    """,
            nativeQuery = true)
    Optional<DeviceToken> register(long memberId, String token, Instant now);

    @Modifying
    @Query("delete from DeviceToken d where d.memberId = :memberId and d.token = :token")
    void deleteByMemberIdAndToken(long memberId, String token);

    @Modifying
    @Query("delete from DeviceToken d where d.memberId = :memberId")
    void deleteAllByMemberId(long memberId);

    @Modifying
    @Query("delete from DeviceToken d where d.token in :tokens")
    void deleteAllByTokenIn(Collection<String> tokens);

    List<DeviceToken> findAllByMemberIdIn(Collection<Long> memberIds);
}
