package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.umc.reply.domain.admin.auth.service.AdminLoginLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminApiTest {

    private static final String URL = "/api/v1/admin";
    private static final String FEEDBACKS = URL + "/feedbacks";
    private static final String NOTICES = URL + "/service-notices";
    private static final String PASSWORD = "temp1234";
    private static final String IP = "203.0.113.1";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AdminLoginLimiter loginLimiter;
    @MockitoBean private Clock clock;

    private final Instant now = Instant.now();
    private String loginId;
    private long memberId;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        given(clock.instant()).willReturn(now);
        loginLimiter.reset(IP);
        loginId = UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO admin_account (login_id, password_hash, temp) VALUES (?, ?, true)")
                .params(loginId, passwordEncoder.encode(PASSWORD))
                .update();
        memberId =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
    }

    @Test
    @DisplayName("회원의 accessToken으로는 관리자 API를 쓸 수 없다")
    void memberToken() throws Exception {
        // given
        String body =
                mockMvc.perform(
                                json(
                                        post("/api/v1/dev/token"),
                                        "{\"memberId\":%d}".formatted(memberId)))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String bearer = "Bearer " + JsonPath.<String>read(body, "$.data.accessToken");

        // when & then
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", bearer))
                .andExpect(status().isOk());
        mockMvc.perform(get(FEEDBACKS).header("Authorization", bearer))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(notice("권한 없는 공지").with(csrf()).header("Authorization", bearer))
                .andExpect(status().isUnauthorized());
        assertThat(noticeCount("권한 없는 공지")).isZero();
    }

    @Test
    @DisplayName("임시 계정은 비밀번호를 바꾸고 다시 로그인해야 관리자 기능을 쓴다")
    void temporaryAccount() throws Exception {
        // given
        MockHttpSession temporary = session(login(PASSWORD, IP));
        mockMvc.perform(get(FEEDBACKS).session(temporary)).andExpect(status().isForbidden());

        // when
        mockMvc.perform(changePassword("short12").session(temporary))
                .andExpect(status().isBadRequest());
        mockMvc.perform(changePassword("changed1").session(temporary)).andExpect(status().isOk());

        // then
        login(PASSWORD, IP).andExpect(status().isUnauthorized());
        MockHttpSession changed = session(login("changed1", IP));
        mockMvc.perform(get(FEEDBACKS).session(changed)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("같은 IP에서 5번 틀리면 아이디를 바꾸거나 맞는 비밀번호를 넣어도 10분 동안 막는다")
    void loginLimit() throws Exception {
        // given
        String validLoginId = loginId;
        for (int i = 0; i < 5; i++) {
            loginId = "wrong-id-" + i;
            login("wrong-password", IP).andExpect(status().isUnauthorized());
        }
        loginId = validLoginId;

        // when & then
        login(PASSWORD, IP)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("COMMON_TOO_MANY_REQUESTS"));
        login(PASSWORD, "203.0.113.2").andExpect(status().isOk());

        given(clock.instant()).willReturn(now.plus(Duration.ofMinutes(10)));
        login(PASSWORD, IP).andExpect(status().isOk());
    }

    @Test
    @DisplayName("로그인에 성공하면 틀린 횟수를 처음부터 센다")
    void loginLimitReset() throws Exception {
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                login("wrong-password", IP).andExpect(status().isUnauthorized());
            }
            login(PASSWORD, IP).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("문의에는 한 번만 답변하고 작성자에게 알림을 남긴다")
    void answerOnce() throws Exception {
        // given
        long id =
                jdbc.sql(
                                """
                                INSERT INTO feedback (member_id, request_key, type, title, content)
                                VALUES (?, gen_random_uuid(), 'INQUIRY', '제목', '내용') RETURNING id
                                """)
                        .param(memberId)
                        .query(Long.class)
                        .single();

        // when
        asAdmin(answer(id, "첫 답변")).andExpect(status().isOk());
        asAdmin(answer(id, "두 번째 답변"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FEEDBACK_ALREADY_ANSWERED"));

        // then
        asAdmin(get(FEEDBACKS + "/" + id))
                .andExpect(jsonPath("$.data.answer").value("첫 답변"))
                .andExpect(jsonPath("$.data.summary.status").value("ANSWERED"));
        assertThat(
                        jdbc.sql(
                                        "SELECT count(*) FROM notification WHERE member_id = ? AND type = 'FEEDBACK_ANSWER'")
                                .param(memberId)
                                .query(Long.class)
                                .single())
                .isOne();
    }

    @Test
    @DisplayName("문의를 고른 순서로 정렬하고, 없는 정렬은 거절한다")
    void feedbackSort() throws Exception {
        // given
        jdbc.sql("DELETE FROM feedback").update();
        createFeedback("답변함", "BUG", "ANSWERED", 3);
        createFeedback("오래된 접수", "SUGGESTION", "RECEIVED", 2);
        createFeedback("새 접수", "INQUIRY", "RECEIVED", 1);
        createFeedback("반영함", "BUG", "APPLIED", 0);

        // when & then
        assertThat(titles("LATEST")).containsExactly("반영함", "새 접수", "오래된 접수", "답변함");
        assertThat(titles("OLDEST")).containsExactly("답변함", "오래된 접수", "새 접수", "반영함");
        assertThat(titles("UNANSWERED")).containsExactly("새 접수", "오래된 접수", "반영함", "답변함");
        assertThat(titles("TYPE")).containsExactly("반영함", "답변함", "새 접수", "오래된 접수");
        asAdmin(get(FEEDBACKS).param("sort", "WRONG")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("공지를 등록하면 가입한 회원이 바로 푸시할 알림으로 받고 보낸 공지 목록에 보인다")
    void notice() throws Exception {
        // given
        String title = "공지 " + UUID.randomUUID();
        List<Long> members = jdbc.sql("SELECT id FROM member").query(Long.class).list();
        assertThat(members).hasSizeGreaterThan(1);

        // when
        String body =
                asAdmin(notice(title))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // then
        int recipients = JsonPath.read(body, "$.data.recipients");
        assertThat(recipients).isEqualTo(members.size());
        assertThat(
                        jdbc.sql(
                                        "SELECT member_id FROM notification WHERE title = ? AND push_at = occurred_at")
                                .param(title)
                                .query(Long.class)
                                .list())
                .containsExactlyInAnyOrderElementsOf(members);
        asAdmin(get(NOTICES))
                .andExpect(jsonPath("$.data[0].id").isNumber())
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.data[?(@.title == '%s')].recipients".formatted(title))
                                .value(recipients));
    }

    private void createFeedback(String title, String type, String status, int daysAgo) {
        jdbc.sql(
                        """
                        INSERT INTO feedback
                            (member_id, request_key, type, title, content, reproduction, status, created_at)
                        VALUES (:memberId, gen_random_uuid(), :type, :title, '내용',
                            CASE WHEN :type = 'BUG' THEN 'YES' END, :status,
                            now() - make_interval(days => :daysAgo))
                        """)
                .param("memberId", memberId)
                .param("type", type)
                .param("title", title)
                .param("status", status)
                .param("daysAgo", daysAgo)
                .update();
    }

    private List<String> titles(String sort) throws Exception {
        String body =
                asAdmin(get(FEEDBACKS).param("sort", sort))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return JsonPath.read(body, "$.data.items[*].title");
    }

    private long noticeCount(String title) {
        return jdbc.sql("SELECT count(*) FROM notification WHERE member_id = ? AND title = ?")
                .params(memberId, title)
                .query(Long.class)
                .single();
    }

    private ResultActions login(String password, String ip) throws Exception {
        return mockMvc.perform(
                post(URL + "/auth/login")
                        .param("loginId", loginId)
                        .param("password", password)
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr(ip);
                            return request;
                        }));
    }

    private MockHttpSession session(ResultActions login) throws Exception {
        return (MockHttpSession)
                login.andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(
                request.with(csrf())
                        .with(user("admin").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    private MockHttpServletRequestBuilder changePassword(String password) {
        return json(post(URL + "/auth/password"), "{\"newPassword\":\"%s\"}".formatted(password))
                .with(csrf());
    }

    private MockHttpServletRequestBuilder answer(long id, String answer) {
        return json(
                post(FEEDBACKS + "/" + id + "/answer"), "{\"answer\":\"%s\"}".formatted(answer));
    }

    private MockHttpServletRequestBuilder notice(String title) {
        return json(post(NOTICES), "{\"title\":\"%s\",\"description\":\"내용\"}".formatted(title));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
