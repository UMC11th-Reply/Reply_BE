package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.never;

import com.umc.reply.domain.notification.entity.NotificationTarget;
import com.umc.reply.domain.notification.enums.NotificationType;
import com.umc.reply.domain.notification.port.PushSetting;
import com.umc.reply.domain.notification.port.PushSettingReader;
import com.umc.reply.domain.notification.repository.DeviceTokenRepository;
import com.umc.reply.domain.notification.service.command.DeviceTokenCommandService;
import com.umc.reply.domain.notification.service.command.NotificationCommandService;
import com.umc.reply.domain.notification.service.command.PushSender;
import com.umc.reply.domain.notification.service.query.NotificationQueryService;
import com.umc.reply.global.external.push.PushClient;
import com.umc.reply.global.external.push.PushMessage;
import java.sql.Connection;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "reply.push.send-cron=-")
@ExtendWith(OutputCaptureExtension.class)
class PushSendTest {

    @Autowired private PushSender pushSender;
    @Autowired private NotificationCommandService notificationCommandService;
    @Autowired private NotificationQueryService notificationQueryService;
    @Autowired private DeviceTokenCommandService deviceTokenCommandService;
    @Autowired private DeviceTokenRepository deviceTokenRepository;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private TransactionTemplate transactionTemplate;
    @MockitoBean private PushClient pushClient;
    @MockitoBean private PushSettingReader pushSettingReader;
    @MockitoBean private Clock clock;

    private final Queue<PushMessage> sent = new ConcurrentLinkedQueue<>();
    private long memberId;
    private String token;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM notification").update();
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        setNow("2027-01-01T00:05:00+09:00");
        givenSetting(new PushSetting(true, true, true, true));
        given(pushClient.isReady()).willReturn(true);
        willAnswer(
                        call -> {
                            assertThat(
                                            TransactionSynchronizationManager
                                                    .isActualTransactionActive())
                                    .isFalse();
                            sent.addAll(call.<List<PushMessage>>getArgument(0));
                            return List.of();
                        })
                .given(pushClient)
                .send(any());
        memberId = createMember();
        token = register(memberId);
    }

    @ParameterizedTest
    @EnumSource(
            mode = Mode.EXCLUDE,
            names = {"MONTHLY_REPORT", "MONTHLY_REFILL", "NOTICE_EXPIRED"})
    @DisplayName("횟수, 서비스 공지, 문의 답변 알림은 밤에도 바로 한 번만 보낸다")
    void now(NotificationType type) {
        create(type);

        pushSender.send();
        pushSender.send();

        assertThat(sentTokens()).containsExactly(token);
    }

    @ParameterizedTest
    @EnumSource(names = {"MONTHLY_REPORT", "MONTHLY_REFILL", "NOTICE_EXPIRED"})
    @DisplayName("리포트 도착, 매월 충전, 공지 기간 종료 알림은 아침 9시에 한 번만 보낸다")
    void morning(NotificationType type) {
        create(type);

        sendAt("2027-01-01T00:05:00+09:00");
        sendAt("2027-01-01T08:59:59+09:00");
        assertThat(sent).isEmpty();

        sendAt("2027-01-01T09:00:00+09:00");
        sendAt("2027-01-01T09:00:10+09:00");
        assertThat(sentTokens()).containsExactly(token);
    }

    @ParameterizedTest
    @CsvSource({
        "2027-01-01T09:00:00+09:00, 2027-01-01T09:00:00+09:00",
        "2027-01-01T09:00:01+09:00, 2027-01-02T09:00:00+09:00",
        "2027-01-01T23:59:59+09:00, 2027-01-02T09:00:00+09:00"
    })
    @DisplayName("아침 9시가 지나 생긴 리포트 알림은 다음 날 아침 9시에 보낸다")
    void nextMorning(String occurredAt, String pushAt) {
        setNow(occurredAt);
        create(NotificationType.MONTHLY_REPORT);

        sendAt(OffsetDateTime.parse(pushAt).minusSeconds(1).toString());
        assertThat(sent).isEmpty();

        sendAt(pushAt);
        assertThat(sentTokens()).containsExactly(token);
    }

    @Test
    @DisplayName("회원의 기기마다 제목과 내용, 화면 이동에 쓰는 값을 보낸다")
    void message() {
        // given
        String tablet = register(memberId);
        register(createMember());
        notificationCommandService.createNotification(
                memberId,
                NotificationType.FEEDBACK_ANSWER,
                "FEEDBACK_ANSWER:41",
                "문의에 답변이 도착했어요",
                "답변을 확인해 보세요",
                NotificationTarget.feedback(41));
        long notificationId = notificationId();

        // when
        pushSender.send();

        // then
        Map<String, String> data =
                Map.of(
                        "notificationId", String.valueOf(notificationId),
                        "type", "FEEDBACK_ANSWER",
                        "target", "{\"feedbackId\":41}");
        assertThat(sent)
                .containsExactlyInAnyOrder(
                        new PushMessage(token, "문의에 답변이 도착했어요", "답변을 확인해 보세요", data),
                        new PushMessage(tablet, "문의에 답변이 도착했어요", "답변을 확인해 보세요", data));
    }

    @Test
    @DisplayName("설명과 이동할 곳이 없는 알림도 보낸다")
    void messageWithoutTarget() {
        create(NotificationType.CREDIT_EXHAUSTED);

        pushSender.send();

        assertThat(sent)
                .containsExactly(
                        new PushMessage(
                                token,
                                "제목",
                                null,
                                Map.of(
                                        "notificationId",
                                        String.valueOf(notificationId()),
                                        "type",
                                        "CREDIT_EXHAUSTED")));
    }

    @ParameterizedTest
    @CsvSource({
        "true, true, false, false, 'AD_REWARD,CREDIT_EXHAUSTED,CREDIT_LOW,FEEDBACK_ANSWER,MONTHLY_REFILL,NOTICE_EXPIRED'",
        "true, false, true, false, 'FEEDBACK_ANSWER,NOTICE_EXPIRED,SERVICE_NOTICE'",
        "true, false, false, true, 'FEEDBACK_ANSWER,MONTHLY_REPORT,NOTICE_EXPIRED'",
        "false, true, true, true, ''"
    })
    @DisplayName("꺼 둔 알림은 보내지 않는다. 공지 기간 종료와 문의 답변은 전체 알림만 따른다")
    void settings(
            boolean all, boolean credit, boolean service, boolean report, String expectedTypes) {
        // given
        givenSetting(new PushSetting(all, credit, service, report));
        for (NotificationType type : NotificationType.values()) {
            create(type);
        }

        // when
        pushSender.send();
        sendAt("2027-01-01T09:00:00+09:00");

        // then
        assertThat(String.join(",", sentTypes())).isEqualTo(expectedTypes);
        assertThat(listSize()).isEqualTo(NotificationType.values().length);
    }

    @Test
    @DisplayName("알림이 꺼져 있을 때 온 알림은 다시 켜도 뒤늦게 보내지 않는다")
    void turnOnLater() {
        givenSetting(new PushSetting(false, true, true, true));
        create(NotificationType.CREDIT_LOW);
        pushSender.send();

        givenSetting(new PushSetting(true, true, true, true));
        pushSender.send();

        assertThat(sent).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"false, true, 1", "true, false, 0"})
    @DisplayName("아침 9시 푸시는 알림이 왔을 때가 아니라 9시의 설정을 따른다")
    void changeBeforeMorning(boolean atArrival, boolean atMorning, int count) {
        // given
        givenSetting(new PushSetting(atArrival, true, true, true));
        create(NotificationType.MONTHLY_REPORT);
        sendAt("2027-01-01T00:05:00+09:00");

        // when
        givenSetting(new PushSetting(atMorning, true, true, true));
        sendAt("2027-01-01T09:00:00+09:00");

        // then
        assertThat(sent).hasSize(count);
    }

    @Test
    @DisplayName("보내기 전에 앱에서 읽었거나 지운 알림은 보내지 않는다")
    void readOrDeleted() {
        // given
        create(NotificationType.MONTHLY_REPORT);
        notificationCommandService.read(memberId, notificationId());
        create(NotificationType.MONTHLY_REFILL);
        notificationCommandService.delete(memberId, notificationId());

        // when
        sendAt("2027-01-01T09:00:00+09:00");

        // then
        assertThat(sent).isEmpty();
    }

    @Test
    @DisplayName("같은 이벤트를 두 번 알려도 한 번만 보내고, 취소된 작업의 알림은 보내지 않는다")
    void onceAndRollback() {
        // given
        create(NotificationType.CREDIT_LOW, "same");
        pushSender.send();
        create(NotificationType.CREDIT_LOW, "same");
        transactionTemplate.executeWithoutResult(status -> {
            create(NotificationType.CREDIT_LOW, "canceled");
            status.setRollbackOnly();
        });

        // when
        pushSender.send();

        // then
        assertThat(sentTokens()).containsExactly(token);
    }

    @ParameterizedTest
    @CsvSource({"2027-01-01T11:59:59+09:00, 1", "2027-01-01T12:00:00+09:00, 0"})
    @DisplayName("서버가 멈췄다 켜져도 3시간 넘게 늦은 푸시는 보내지 않는다")
    void tooLate(String restartedAt, int count) {
        create(NotificationType.MONTHLY_REPORT);

        sendAt(restartedAt);

        assertThat(sent).hasSize(count);
        assertThat(listSize()).isOne();
    }

    @Test
    @DisplayName("더는 받을 수 없는 기기만 지운다")
    void deleteUnregistered() {
        // given
        String gone = register(memberId);
        willReturn(List.of(gone)).given(pushClient).send(any());
        create(NotificationType.CREDIT_LOW);

        // when
        pushSender.send();

        // then
        assertThat(tokensOf(memberId)).containsExactly(token);
    }

    @Test
    @DisplayName("보내지 못해도 알림은 남고 다음 알림을 보낸다. 다시 보내지 않으며 로그에 내용을 남기지 않는다")
    void failure(CapturedOutput output) {
        // given
        willAnswer(
                        call -> {
                            throw new IllegalStateException(token + " 제목");
                        })
                .willAnswer(call -> {
                    sent.addAll(call.<List<PushMessage>>getArgument(0));
                    return List.of();
                })
                .given(pushClient)
                .send(any());
        create(NotificationType.CREDIT_LOW);
        pushSender.send();

        // when
        create(NotificationType.CREDIT_EXHAUSTED);
        pushSender.send();

        // then
        assertThat(sentTypes()).containsExactly("CREDIT_EXHAUSTED");
        assertThat(listSize()).isEqualTo(2);
        assertThat(output)
                .contains("푸시를 보내지 못했습니다. count=1, exception=java.lang.IllegalStateException")
                .doesNotContain(token, "제목");
    }

    @Test
    @DisplayName("한 회원의 알림 설정을 읽지 못해도 다른 회원에게는 보낸다")
    void settingFailure(CapturedOutput output) {
        // given
        long other = createMember();
        register(other);
        given(pushSettingReader.read(other)).willThrow(new IllegalStateException("탈퇴한 회원"));
        notificationCommandService.createNotification(
                other, NotificationType.CREDIT_LOW, "c", "제목", null, null);
        create(NotificationType.CREDIT_LOW);

        // when
        pushSender.send();

        // then
        assertThat(sentTokens()).containsExactly(token);
        assertThat(output)
                .contains("알림 설정을 읽지 못해 푸시를 보내지 않았습니다. exception=java.lang.IllegalStateException");
    }

    @Test
    @DisplayName("보내려는 사이에 다른 회원이 로그인한 휴대폰에는 이전 회원의 알림을 보내지 않는다")
    void ownerChanged() {
        long other = createMember();
        create(NotificationType.CREDIT_LOW);
        willAnswer(
                        call -> {
                            deviceTokenCommandService.register(other, token);
                            return new PushSetting(true, true, true, true);
                        })
                .given(pushSettingReader)
                .read(memberId);

        pushSender.send();

        assertThat(sent).isEmpty();
    }

    @Test
    @DisplayName("한 번에 가져오는 100개를 넘어도 모두 한 번씩 보낸다")
    void manyNotifications() {
        IntStream.rangeClosed(1, 201).forEach(i -> create(NotificationType.CREDIT_LOW, "c" + i));

        pushSender.send();

        assertThat(sent)
                .extracting(message -> message.data().get("notificationId"))
                .hasSize(201)
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("다른 서버가 보내고 있는 알림은 기다리지 않고 건너뛴다")
    void otherServer() throws Exception {
        // given
        create(NotificationType.CREDIT_LOW);
        long taken = notificationId();
        create(NotificationType.CREDIT_EXHAUSTED);

        // when
        try (Connection other = dataSource.getConnection()) {
            other.setAutoCommit(false);
            try (var statement = other.createStatement()) {
                statement.execute("UPDATE notification SET push_at = NULL WHERE id = " + taken);
                CompletableFuture.runAsync(pushSender::send).get(5, TimeUnit.SECONDS);
            }
            other.commit();
        }
        pushSender.send();

        // then
        assertThat(sentTypes()).containsExactly("CREDIT_EXHAUSTED");
    }

    @Test
    @DisplayName("푸시 키를 넣지 않은 서버는 보내지 않고, 키를 넣으면 그때부터 보낸다")
    void notReady() {
        given(pushClient.isReady()).willReturn(false);
        create(NotificationType.CREDIT_LOW);
        pushSender.send();
        then(pushClient).should(never()).send(any());

        given(pushClient.isReady()).willReturn(true);
        pushSender.send();
        assertThat(sentTokens()).containsExactly(token);
    }

    @Test
    @DisplayName("회원의 알림 설정이 연결되지 않은 서버는 보내지 않는다")
    void settingNotConnected() {
        // given
        PushSender notConnected =
                new PushSender(
                        new StaticListableBeanFactory().getBeanProvider(PushSettingReader.class),
                        pushClient,
                        notificationCommandService,
                        deviceTokenCommandService,
                        deviceTokenRepository,
                        jsonMapper);
        create(NotificationType.CREDIT_LOW);

        // when & then
        notConnected.send();
        assertThat(sent).isEmpty();

        pushSender.send();
        assertThat(sentTokens()).containsExactly(token);
    }

    @Test
    @DisplayName("로그인이 만료된 회원의 기기를 모두 지우고 다른 회원의 기기는 남긴다")
    void deleteAll() {
        long other = createMember();
        String otherToken = register(other);
        register(memberId);

        deviceTokenCommandService.deleteAll(memberId);

        assertThat(tokensOf(memberId)).isEmpty();
        assertThat(tokensOf(other)).containsExactly(otherToken);
    }

    private void create(NotificationType type) {
        create(type, type.name());
    }

    private void create(NotificationType type, String dedupKey) {
        notificationCommandService.createNotification(memberId, type, dedupKey, "제목", null, null);
    }

    private void sendAt(String now) {
        setNow(now);
        pushSender.send();
    }

    private void setNow(String now) {
        given(clock.instant()).willReturn(OffsetDateTime.parse(now).toInstant());
    }

    private void givenSetting(PushSetting setting) {
        given(pushSettingReader.read(anyLong())).willReturn(setting);
    }

    private List<String> sentTokens() {
        return sent.stream().map(PushMessage::token).toList();
    }

    private List<String> sentTypes() {
        return sent.stream().map(message -> message.data().get("type")).sorted().toList();
    }

    private int listSize() {
        return notificationQueryService.getMyNotifications(memberId).items().size();
    }

    /** 마지막에 저장한 알림 */
    private long notificationId() {
        return jdbc.sql("SELECT max(id) FROM notification").query(Long.class).single();
    }

    private String register(long memberId) {
        String token = "token-" + UUID.randomUUID();
        deviceTokenCommandService.register(memberId, token);
        return token;
    }

    private List<String> tokensOf(long memberId) {
        return jdbc.sql("SELECT token FROM device_token WHERE member_id = ? ORDER BY id")
                .param(memberId)
                .query(String.class)
                .list();
    }

    private long createMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }
}
