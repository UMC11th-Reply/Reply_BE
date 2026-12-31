package com.umc.reply.domain.notification.service.command;

import com.umc.reply.domain.notification.entity.DeviceToken;
import com.umc.reply.domain.notification.entity.Notification;
import com.umc.reply.domain.notification.port.PushSettingReader;
import com.umc.reply.domain.notification.repository.DeviceTokenRepository;
import com.umc.reply.global.external.push.PushClient;
import com.umc.reply.global.external.push.PushMessage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 저장된 알림을 휴대폰 푸시로 보낸다.
 *
 * <p>FCM은 트랜잭션 밖에서 부른다. 보내지 못한 푸시는 다시 보내지 않고 앱의 알림 목록에만 남긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushSender {

    /** 회원의 알림 설정이 연결되지 않은 서버에서는 보내지 않는다. */
    private final ObjectProvider<PushSettingReader> pushSettingReaderProvider;

    private final PushClient pushClient;
    private final NotificationCommandService notificationCommandService;
    private final DeviceTokenCommandService deviceTokenCommandService;
    private final DeviceTokenRepository deviceTokenRepository;
    private final JsonMapper jsonMapper;

    /** 10초마다 보낼 시각이 된 알림을 찾아 보낸다. */
    @Scheduled(cron = "${reply.push.send-cron:*/10 * * * * *}")
    public void send() {
        PushSettingReader pushSettingReader = pushSettingReaderProvider.getIfAvailable();
        if (pushSettingReader == null || !pushClient.isReady()) {
            return;
        }
        List<Notification> notifications = notificationCommandService.takeDuePushes();
        while (!notifications.isEmpty()) {
            try {
                send(notifications, pushSettingReader);
            } catch (RuntimeException e) {
                // 예외 메시지에 기기 토큰이 섞일 수 있어 종류만 남긴다.
                log.warn(
                        "푸시를 보내지 못했습니다. count={}, exception={}",
                        notifications.size(),
                        e.getClass().getName());
            }
            notifications = notificationCommandService.takeDuePushes();
        }
    }

    private void send(List<Notification> notifications, PushSettingReader pushSettingReader) {
        List<Notification> allowed =
                notifications.stream()
                        .filter(notification -> isAllowed(notification, pushSettingReader))
                        .toList();
        // 그사이 다른 회원이 로그인한 휴대폰으로 가지 않게 기기는 보내기 직전에 읽는다.
        Map<Long, List<DeviceToken>> devices =
                deviceTokenRepository
                        .findAllByMemberIdIn(
                                allowed.stream()
                                        .map(Notification::getMemberId)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.groupingBy(DeviceToken::getMemberId));
        List<PushMessage> messages =
                allowed.stream()
                        .flatMap(notification ->
                                devices.getOrDefault(notification.getMemberId(), List.of()).stream()
                                        .map(device -> toMessage(notification, device)))
                        .toList();
        List<String> unregistered = pushClient.send(messages);
        if (!unregistered.isEmpty()) {
            deviceTokenCommandService.deleteUnregistered(unregistered);
        }
    }

    /** 한 회원의 알림 설정을 읽지 못해도 함께 가져온 다른 회원의 푸시는 보낸다. */
    private boolean isAllowed(Notification notification, PushSettingReader pushSettingReader) {
        try {
            return pushSettingReader
                    .read(notification.getMemberId())
                    .allows(notification.getType());
        } catch (RuntimeException e) {
            log.warn("알림 설정을 읽지 못해 푸시를 보내지 않았습니다. exception={}", e.getClass().getName());
            return false;
        }
    }

    /** target은 알림 목록 API와 같은 모양의 JSON이다. FCM은 글자만 받아 문자열로 넣는다. */
    private PushMessage toMessage(Notification notification, DeviceToken device) {
        Map<String, String> data = new HashMap<>();
        data.put("notificationId", String.valueOf(notification.getId()));
        data.put("type", notification.getType().name());
        if (notification.getTarget() != null) {
            data.put("target", jsonMapper.writeValueAsString(notification.getTarget()));
        }
        return new PushMessage(
                device.getToken(), notification.getTitle(), notification.getDescription(), data);
    }
}
