package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.notification.port.PushSetting;
import com.umc.reply.domain.notification.port.PushSettingReader;
import com.umc.reply.global.external.storage.PresignedUpload;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import software.amazon.awssdk.core.exception.SdkClientException;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MemberApiTest {

    private static final String ME = "/api/v1/members/me";
    private static final String SETTINGS = ME + "/settings";
    private static final String IMAGE = ME + "/profile-image";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private StorageClient storageClient;
    @Autowired private PushSettingReader pushSettingReader;

    private long memberId;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM terms").update();
        memberId = member("KAKAO", "member-api-1");
    }

    @AfterEach
    void clear() {
        jdbc.sql(
                        """
                        DELETE FROM member WHERE id IN (
                          SELECT member_id FROM social_account
                          WHERE provider_user_id LIKE 'member-api-%')
                        """)
                .update();
        jdbc.sql("DELETE FROM terms").update();
    }

    @Test
    @DisplayName("로그인한 회원의 정보만 준다")
    void myInfo() throws Exception {
        long other = member("APPLE", "member-api-2");
        long terms =
                jdbc.sql(
                                """
                                INSERT INTO terms (type, version, required, content_url, effective_at)
                                VALUES ('SERVICE', '1', true, 'https://example.com', now())
                                RETURNING id
                                """)
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        "INSERT INTO member_terms_agreement (member_id, terms_id, agreed) VALUES (?, ?, true)")
                .params(memberId, terms)
                .update();

        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(memberId))
                .andExpect(jsonPath("$.data.provider").value("KAKAO"))
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(true))
                .andExpect(jsonPath("$.data.createdAt").value(endsWith("+09:00")));
        mockMvc.perform(get(ME).with(login(other)))
                .andExpect(jsonPath("$.data.id").value(other))
                .andExpect(jsonPath("$.data.provider").value("APPLE"))
                .andExpect(jsonPath("$.data.requiredTermsAgreed").value(false));
    }

    @Test
    @DisplayName("로그인하지 않았거나 탈퇴한 회원이면 401이다")
    void unauthorized() throws Exception {
        mockMvc.perform(get(ME)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(SETTINGS)).andExpect(status().isUnauthorized());

        jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        mockMvc.perform(get(SETTINGS).with(login(memberId))).andExpect(status().isUnauthorized());
        change("{\"allAlert\":false}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("보낸 알림 설정만 바뀌고, 전체 알림을 껐다 켜도 나머지는 그대로다")
    void settings() throws Exception {
        long other = member("APPLE", "member-api-2");
        expectSettings(
                mockMvc.perform(get(SETTINGS).with(login(memberId))), true, true, false, true);

        expectSettings(change("{\"serviceAlert\":true}"), true, true, true, true);
        expectSettings(
                change("{\"allAlert\":false,\"creditAlert\":false}"), false, false, true, true);
        expectSettings(change("{\"allAlert\":true}"), true, false, true, true);
        expectSettings(change("{}"), true, false, true, true);
        expectSettings(
                mockMvc.perform(get(SETTINGS).with(login(memberId))), true, false, true, true);
        expectSettings(mockMvc.perform(get(SETTINGS).with(login(other))), true, true, false, true);

        // 푸시를 보낼 때도 저장한 설정을 따른다.
        assertThat(pushSettingReader.read(memberId))
                .isEqualTo(new PushSetting(true, false, true, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "1", "\"true\"", "\"\"", "{}", "[]"})
    @DisplayName("알림 설정이 true나 false가 아니면 400이고 아무것도 바뀌지 않는다")
    void invalidSettings(String value) throws Exception {
        change("{\"allAlert\":false,\"reportAlert\":" + value + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        expectSettings(
                mockMvc.perform(get(SETTINGS).with(login(memberId))), true, true, false, true);
    }

    @Test
    @DisplayName("본인 전용 키로 프로필 사진 업로드 주소를 준다")
    void profileImageUploadUrl() throws Exception {
        given(storageClient.presignUpload(any(), eq("image/png"), eq(1000L), any()))
                .willReturn(new PresignedUpload("https://s3.example.com/put", Instant.now()));

        image(post(IMAGE + "/upload-url"), "{\"contentType\":\"image/png\",\"sizeBytes\":1000}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadUrl").value("https://s3.example.com/put"))
                .andExpect(
                        jsonPath("$.data.imageKey").value(startsWith("profile/" + memberId + "/")))
                .andExpect(jsonPath("$.data.imageKey").value(endsWith(".png")));
        for (String body :
                List.of(
                        "{\"contentType\":\"image/gif\",\"sizeBytes\":1000}",
                        "{\"contentType\":\"image/png\",\"sizeBytes\":10485761}")) {
            image(post(IMAGE + "/upload-url"), body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEMBER_PROFILE_IMAGE_INVALID"));
        }
        for (String size : List.of("0", "12.5")) {
            image(
                            post(IMAGE + "/upload-url"),
                            "{\"contentType\":\"image/png\",\"sizeBytes\":" + size + "}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        }
    }

    @Test
    @DisplayName("사진을 저장하면 내 정보에 보이고, 바꾸거나 지우면 이전 파일을 지운다")
    void changeProfileImage() throws Exception {
        String first = key(memberId);
        String second = key(memberId);
        given(storageClient.exists(any())).willReturn(true);
        given(storageClient.presignDownload(eq(first), any())).willReturn("https://s3/first");
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(jsonPath("$.data.profileImageUrl").value(nullValue()));

        save(first).andExpect(status().isOk());
        save(first).andExpect(status().isOk());
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(jsonPath("$.data.profileImageUrl").value("https://s3/first"));
        verify(storageClient, never()).delete(any());

        willThrow(SdkClientException.create("down")).given(storageClient).delete(first);
        save(second).andExpect(status().isOk());
        verify(storageClient).delete(first);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(delete(IMAGE).with(login(memberId))).andExpect(status().isOk());
        }
        verify(storageClient, times(1)).delete(second);
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(jsonPath("$.data.profileImageUrl").value(nullValue()));
    }

    @Test
    @DisplayName("남의 사진, 틀린 키, 올리지 않은 사진은 저장하지 않는다")
    void invalidProfileImage() throws Exception {
        given(storageClient.exists(any())).willReturn(true);
        for (String key :
                List.of(
                        key(memberId + 1),
                        "feedback/" + memberId + "/" + UUID.randomUUID() + ".png",
                        "profile/" + memberId + "/../" + UUID.randomUUID() + ".png")) {
            save(key)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEMBER_PROFILE_IMAGE_INVALID"));
        }
        given(storageClient.exists(any())).willReturn(false);
        save(key(memberId)).andExpect(status().isBadRequest());
        mockMvc.perform(get(ME).with(login(memberId)))
                .andExpect(jsonPath("$.data.profileImageUrl").value(nullValue()));
    }

    private static String key(long memberId) {
        return "profile/" + memberId + "/" + UUID.randomUUID() + ".png";
    }

    private ResultActions save(String imageKey) throws Exception {
        return image(put(IMAGE), "{\"imageKey\":\"" + imageKey + "\"}");
    }

    private ResultActions image(MockHttpServletRequestBuilder request, String body)
            throws Exception {
        return mockMvc.perform(
                request.with(login(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private ResultActions change(String body) throws Exception {
        return mockMvc.perform(
                patch(SETTINGS)
                        .with(login(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private static void expectSettings(
            ResultActions result, boolean all, boolean credit, boolean service, boolean report)
            throws Exception {
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allAlert").value(all))
                .andExpect(jsonPath("$.data.creditAlert").value(credit))
                .andExpect(jsonPath("$.data.serviceAlert").value(service))
                .andExpect(jsonPath("$.data.reportAlert").value(report));
    }

    private long member(String provider, String providerUserId) {
        long id =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        "INSERT INTO social_account (member_id, provider, provider_user_id) VALUES (?, ?, ?)")
                .params(id, provider, providerUserId)
                .update();
        return id;
    }

    private static RequestPostProcessor login(long memberId) {
        return jwt().jwt(token -> token.subject(String.valueOf(memberId)));
    }
}
