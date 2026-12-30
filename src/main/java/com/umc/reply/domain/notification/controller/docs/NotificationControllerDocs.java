package com.umc.reply.domain.notification.controller.docs;

import com.umc.reply.domain.notification.dto.response.NotificationListResponse;
import com.umc.reply.domain.notification.dto.response.NotificationReadAllResponse;
import com.umc.reply.domain.notification.dto.response.NotificationReadResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;

@Tag(name = "알림")
public interface NotificationControllerDocs {

    @Operation(
            summary = "[D108] 인앱 알림 목록 조회",
            description =
                    """
                    최근 1개월 알림을 최신순으로 돌려줍니다. 조회해도 읽음 상태는 바뀌지 않습니다.
                    readAt이 null인 알림이 하나라도 있으면 홈 배지를 표시합니다.
                    """)
    ApiResponse<NotificationListResponse> getMyNotifications(long memberId);

    @Operation(
            summary = "[D108] 알림 단건 읽음",
            description = "여러 번 불러도 처음 읽은 시각을 돌려줍니다.\n- 404: NOTIFICATION_NOT_FOUND")
    ApiResponse<NotificationReadResponse> read(long memberId, @Positive long notificationId);

    @Operation(
            summary = "[D108] 알림 모두 읽음",
            description = "최근 1개월의 안 읽은 알림을 모두 읽음 처리합니다. 새로 읽은 알림이 없으면 readCount는 0입니다.")
    ApiResponse<NotificationReadAllResponse> readAll(long memberId);

    @Operation(
            summary = "[D108] 알림 단건 삭제",
            description = "이미 지운 알림을 다시 지우면 404입니다.\n- 404: NOTIFICATION_NOT_FOUND")
    ApiResponse<Void> delete(long memberId, @Positive long notificationId);
}
