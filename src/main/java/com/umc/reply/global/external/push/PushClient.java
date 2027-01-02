package com.umc.reply.global.external.push;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** 휴대폰 푸시를 보내는 FCM. 서비스 계정 키를 넣지 않은 서버에서는 보내지 않는다. */
@Slf4j
@Component
public class PushClient {

    /** FCM이 한 번에 받는 메시지 수 */
    private static final int MAX_MESSAGES = 500;

    private static final int TIMEOUT_MILLIS = 5_000;

    private final FirebaseApp firebaseApp;

    @Autowired
    public PushClient(@Value("${reply.push.credentials}") Resource credentials) throws IOException {
        this(credentials == null ? null : options(credentials));
    }

    /** 이름을 정하지 않으면 테스트처럼 한 JVM에서 서버를 여러 번 켤 때 이름이 겹쳐 켜지지 않는다. */
    PushClient(FirebaseOptions options) {
        this.firebaseApp =
                options == null
                        ? null
                        : FirebaseApp.initializeApp(options, "push-" + UUID.randomUUID());
    }

    private static FirebaseOptions options(Resource credentials) throws IOException {
        try (InputStream key = credentials.getInputStream()) {
            return FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(key))
                    .setConnectTimeout(TIMEOUT_MILLIS)
                    .setReadTimeout(TIMEOUT_MILLIS)
                    .build();
        }
    }

    public boolean isReady() {
        return firebaseApp != null;
    }

    /**
     * 기기마다 푸시를 보낸다. 일부 기기에 보내지 못해도 예외를 던지지 않는다. 외부 호출이므로 트랜잭션 밖에서 부른다.
     *
     * @return 앱을 지우는 등으로 더는 푸시를 받을 수 없는 기기 토큰
     */
    public List<String> send(List<PushMessage> messages) {
        List<String> unregistered = new ArrayList<>();
        Map<String, Integer> failures = new TreeMap<>();
        for (int from = 0; from < messages.size(); from += MAX_MESSAGES) {
            List<PushMessage> part =
                    messages.subList(from, Math.min(from + MAX_MESSAGES, messages.size()));
            List<SendResponse> responses = sendEach(part);
            for (int i = 0; i < part.size(); i++) {
                if (responses.get(i).isSuccessful()) {
                    continue;
                }
                FirebaseMessagingException e = responses.get(i).getException();
                if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                    unregistered.add(part.get(i).token());
                }
                failures.merge(codeOf(e), 1, Integer::sum);
            }
        }
        if (!failures.isEmpty()) {
            log.warn("푸시를 받지 못한 기기가 있습니다. {}", failures);
        }
        return unregistered;
    }

    private List<SendResponse> sendEach(List<PushMessage> messages) {
        try {
            return FirebaseMessaging.getInstance(firebaseApp)
                    .sendEach(messages.stream().map(PushClient::toMessage).toList())
                    .getResponses();
        } catch (FirebaseMessagingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 앱이 등록한 값이 예전 기기 토큰이든 새 방식의 FID든 token에는 넣을 수 있다. fid에는 FID만 들어간다. */
    @SuppressWarnings("deprecation")
    private static Message toMessage(PushMessage message) {
        return Message.builder()
                .setToken(message.token())
                .setNotification(
                        Notification.builder()
                                .setTitle(message.title())
                                .setBody(message.body())
                                .build())
                .putAllData(message.data())
                // 아이폰은 소리를 정하지 않으면 소리 없이 알림만 띄운다.
                .setApnsConfig(
                        ApnsConfig.builder()
                                .setAps(Aps.builder().setSound("default").build())
                                .build())
                .build();
    }

    private static String codeOf(FirebaseMessagingException e) {
        return e.getMessagingErrorCode() == null
                ? e.getErrorCode().name()
                : e.getMessagingErrorCode().name();
    }

    @PreDestroy
    void close() {
        if (firebaseApp != null) {
            firebaseApp.delete();
        }
    }
}
