package com.umc.reply.domain.notification.repository;

import com.umc.reply.domain.notification.entity.Notification;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** 같은 이벤트가 동시에 와도 한 줄만 만든다. 지운 알림이나 없는 회원이어도 만들지 않는다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO notification
                        (member_id, type, dedup_key, title, description, target, occurred_at)
                    SELECT id, :type, :dedupKey, :title, :description, CAST(:target AS jsonb), :now
                    FROM member WHERE id = :memberId
                    ON CONFLICT (member_id, dedup_key) DO NOTHING
                    """,
            nativeQuery = true)
    void insertIfAbsent(
            long memberId,
            String type,
            String dedupKey,
            String title,
            String description,
            String target,
            Instant now);

    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO notification (member_id, type, dedup_key, title, description, occurred_at)
                    SELECT id, 'SERVICE_NOTICE', :dedupKey, :title, :description, :now FROM member
                    """,
            nativeQuery = true)
    int insertServiceNotice(String dedupKey, String title, String description, Instant now);

    @Query(
            """
            select n from Notification n
            where n.memberId = :memberId and n.deletedAt is null and n.occurredAt >= :from
            order by n.occurredAt desc, n.id desc
            """)
    List<Notification> findVisible(long memberId, Instant from);

    /** 읽음과 삭제가 동시에 오면 한 요청씩 차례로 처리한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Notification> findWithLockByIdAndMemberIdAndDeletedAtIsNull(long id, long memberId);

    /** 새로 읽은 알림 수를 돌려준다. 이미 읽은 알림의 읽은 시각은 바꾸지 않는다. */
    @Modifying
    @Query(
            """
            update Notification n set n.readAt = :now
            where n.memberId = :memberId and n.deletedAt is null and n.occurredAt >= :from
              and n.readAt is null
            """)
    int markAllRead(long memberId, Instant from, Instant now);
}
