package com.umc.reply.domain.notification.entity;

import com.umc.reply.domain.notification.enums.NotificationType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.ZonedDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 회원이 받은 알림. 지워도 같은 이벤트로 다시 생기지 않게 줄은 남긴다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    private static final int VISIBLE_MONTHS = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long memberId;

    @Enumerated(EnumType.STRING)
    private NotificationType type;

    private String title;

    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    private NotificationTarget target;

    /** 같은 이벤트인지 구분하는 값. 회원마다 한 번만 저장한다. */
    private String dedupKey;

    private Instant occurredAt;

    private Instant readAt;

    private Instant deletedAt;

    /** 푸시를 보낼 시각. 보내기 직전에 null로 바꾼다. */
    private Instant pushAt;

    /** 이 시각부터 받은 알림만 목록에 보이고 모두 읽음에 들어간다. */
    public static Instant visibleFrom(ZonedDateTime now) {
        return now.minusMonths(VISIBLE_MONTHS).toInstant();
    }

    /** 이미 읽었으면 처음 읽은 시각을 그대로 둔다. */
    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public void delete(Instant now) {
        deletedAt = now;
    }
}
