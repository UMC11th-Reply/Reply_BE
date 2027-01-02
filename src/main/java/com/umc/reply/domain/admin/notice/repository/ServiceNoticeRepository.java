package com.umc.reply.domain.admin.notice.repository;

import com.umc.reply.domain.admin.notice.dto.ServiceNoticeResponse;
import com.umc.reply.domain.notification.entity.Notification;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface ServiceNoticeRepository extends Repository<Notification, Long> {

    /** 공지는 회원마다 한 줄씩 저장되므로 같은 공지끼리 묶고 가장 작은 알림 ID를 공지 ID로 쓴다. 탈퇴한 회원은 받은 회원 수에서 빠진다. */
    @Query(
            """
            select new com.umc.reply.domain.admin.notice.dto.ServiceNoticeResponse(
                min(n.id), n.title, n.description, n.occurredAt, count(n))
            from Notification n
            where n.type = com.umc.reply.domain.notification.enums.NotificationType.SERVICE_NOTICE
            group by n.dedupKey, n.title, n.description, n.occurredAt
            order by n.occurredAt desc
            """)
    List<ServiceNoticeResponse> findRecent(Limit limit);
}
