package com.umc.reply.domain.reply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.reply.controller.ReplyController;
import com.umc.reply.domain.reply.dto.request.ReplySaveRequest;
import com.umc.reply.domain.reply.dto.response.ReplySaveResponse;
import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import com.umc.reply.domain.reply.service.command.ReplyCommandService;
import com.umc.reply.domain.reply.service.command.ReplyDeleteCommandService;
import com.umc.reply.domain.reply.service.query.ReplyQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.security.SecurityConfig;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(ReplyController.class)
@Import(SecurityConfig.class)
class ReplyControllerTest {

    private static final String URL = "/api/v1/replies";
    private static final String KEY_HEADER = "Idempotency-Key";
    private static final UUID KEY = UUID.fromString("6f1c2a9e-3b57-4d1f-9a40-2f6f0c1b7e55");
    private static final String BODY =
            """
            {"generationId":101,"review":"포장이 아쉬웠어요.","content":"죄송합니다.","rating":3,
             "situation":"COMPLAINT","causes":["PACKAGING"],"urgent":false}
            """;

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ReplyCommandService replyCommandService;
    @MockitoBean private ReplyQueryService replyQueryService;
    @MockitoBean private ReplyDeleteCommandService replyDeleteCommandService;

    @Test
    @DisplayName("저장하면 201과 답글 번호, 시간대가 있는 저장 시각을 받는다")
    void save() throws Exception {
        // given
        given(replyCommandService.save(eq(1L), eq(KEY), any())).willReturn(response());

        // when & then
        mockMvc.perform(save(BODY))
                .andExpect(status().isCreated())
                .andExpect(
                        content()
                                .json(
                                        """
                                        {"success":true,"code":"SUCCESS",
                                         "message":"요청에 성공했습니다.",
                                         "data":{"id":15,"createdAt":"2026-12-28T14:00:00+09:00"}}
                                        """,
                                        JsonCompareMode.STRICT));
        then(replyCommandService)
                .should()
                .save(
                        1L,
                        KEY,
                        new ReplySaveRequest(
                                101L,
                                "포장이 아쉬웠어요.",
                                "죄송합니다.",
                                (short) 3,
                                ReviewSituation.COMPLAINT,
                                List.of(ReviewCause.PACKAGING),
                                false));
    }

    @Test
    @DisplayName("로그인하지 않으면 저장할 수 없다")
    void unauthorized() throws Exception {
        mockMvc.perform(
                        post(URL)
                                .header(KEY_HEADER, KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        verifyNoInteractions(replyCommandService);
    }

    @Test
    @DisplayName("요청 키가 없으면 400 응답을 받는다")
    void missingKey() throws Exception {
        mockMvc.perform(
                        post(URL)
                                .with(jwt().jwt(token -> token.subject("1")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(replyCommandService);
    }

    @ParameterizedTest
    @DisplayName("요청 키가 UUID가 아니면 400 응답을 받는다")
    @ValueSource(strings = {"", "retry-1"})
    void invalidKey(String key) throws Exception {
        mockMvc.perform(
                        post(URL)
                                .with(jwt().jwt(token -> token.subject("1")))
                                .header(KEY_HEADER, key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(replyCommandService);
    }

    @ParameterizedTest
    @DisplayName("필수값이 없거나 범위를 벗어나면 틀린 칸을 알려준다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    "generationId":101        | "generationId":null                 | generationId
                    "content":"죄송합니다."     | "content":null                      | content
                    "content":"죄송합니다."     | "content":""                        | content
                    "content":"죄송합니다."     | "content":" \\n\\u00a0\\u3000"       | content
                    "content":"죄송합니다."     | "content":"가\\u0000"               | content
                    "content":"죄송합니다."     | "content":"가\\ud83d"               | content
                    "review":"포장이 아쉬웠어요." | "review":"  "                       | review
                    "review":"포장이 아쉬웠어요." | "review":"가\\u0000"                | review
                    "review":"포장이 아쉬웠어요." | "review":"\\ude00가"                | review
                    "rating":3                | "rating":0                          | rating
                    "rating":3                | "rating":6                          | rating
                    "situation":"COMPLAINT"   | "situation":null                    | situation
                    "causes":["PACKAGING"]    | "causes":null                       | causes
                    "causes":["PACKAGING"]    | "causes":["TASTE","PRICE","DELAY"]  | causes
                    "causes":["PACKAGING"]    | "causes":["TASTE","TASTE"]          | causes
                    "causes":["PACKAGING"]    | "causes":[null]                     | causes[0]
                    "urgent":false            | "urgent":null                       | urgent
                    """)
    void invalidField(String original, String changed, String field) throws Exception {
        mockMvc.perform(save(BODY.replace(original, changed)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data['" + field + "']").isNotEmpty());
        verifyNoInteractions(replyCommandService);
    }

    @ParameterizedTest
    @DisplayName("없는 코드나 형식이 다른 값을 보내면 400 응답을 받는다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    "situation":"COMPLAINT" | "situation":"ANGRY"
                    "situation":"COMPLAINT" | "situation":0
                    "situation":"COMPLAINT" | "situation":"0"
                    "situation":"COMPLAINT" | "situation":""
                    "causes":["PACKAGING"]  | "causes":["WEATHER"]
                    "causes":["PACKAGING"]  | "causes":[0]
                    "causes":["PACKAGING"]  | "causes":"PACKAGING"
                    "rating":3              | "rating":"좋아요"
                    "rating":3              | "rating":3.5
                    "rating":3              | "rating":"3"
                    "rating":3              | "rating":70000
                    "generationId":101      | "generationId":"가"
                    """)
    void unreadable(String original, String changed) throws Exception {
        mockMvc.perform(save(BODY.replace(original, changed)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(replyCommandService);
    }

    @Test
    @DisplayName("리뷰가 없으면 리뷰에서 나온 값을 받지 않는다")
    void valuesWithoutReview() throws Exception {
        // given
        String body =
                BODY.replace("\"포장이 아쉬웠어요.\"", "null")
                        .replace("\"urgent\":false", "\"urgent\":true");

        // when & then
        mockMvc.perform(save(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data.rating").isNotEmpty())
                .andExpect(jsonPath("$.data.situation").isNotEmpty())
                .andExpect(jsonPath("$.data.causes").isNotEmpty())
                .andExpect(jsonPath("$.data.urgent").isNotEmpty());
        verifyNoInteractions(replyCommandService);
    }

    @Test
    @DisplayName("리뷰는 이모지도 한 글자로 세어 1,000자까지 받고, 답글은 길이를 제한하지 않는다")
    void length() throws Exception {
        // given
        given(replyCommandService.save(eq(1L), eq(KEY), any())).willReturn(response());
        String longContent = BODY.replace("죄송합니다.", "가".repeat(3000));

        // when & then
        mockMvc.perform(save(longContent.replace("포장이 아쉬웠어요.", "😀".repeat(1000))))
                .andExpect(status().isCreated());
        mockMvc.perform(save(longContent.replace("포장이 아쉬웠어요.", "😀".repeat(1001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.review").isNotEmpty());
    }

    @Test
    @DisplayName("같은 키로 다른 내용을 보내면 409 응답을 받는다")
    void duplicateRequest() throws Exception {
        // given
        given(replyCommandService.save(eq(1L), eq(KEY), any()))
                .willThrow(new BusinessException(CommonErrorCode.DUPLICATE_REQUEST));

        // when & then
        mockMvc.perform(save(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMON_DUPLICATE_REQUEST"));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("입력 오류나 서버 오류가 나도 리뷰와 답글을 로그와 응답에 남기지 않는다")
    void noLeak(CapturedOutput output) throws Exception {
        // given
        given(replyCommandService.save(eq(1L), eq(KEY), any()))
                .willThrow(new IllegalStateException("포장이 아쉬웠어요. 죄송합니다."));

        // when
        String invalid =
                mockMvc.perform(save(BODY.replace("\"rating\":3", "\"rating\":9")))
                        .andExpect(status().isBadRequest())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String failed =
                mockMvc.perform(save(BODY))
                        .andExpect(status().isInternalServerError())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // then
        assertThat(output.getAll() + invalid + failed)
                .contains("처리하지 못한 예외")
                .doesNotContain("포장이 아쉬웠어요", "죄송합니다");
    }

    @Test
    @DisplayName("요청을 글로 바꿔도 리뷰와 답글이 나오지 않는다")
    void requestToString() {
        // given
        var request =
                new ReplySaveRequest(
                        101L,
                        "포장이 아쉬웠어요.",
                        "죄송합니다.",
                        null,
                        ReviewSituation.COMPLAINT,
                        List.of(),
                        false);

        // when & then
        assertThat(request).hasToString("ReplySaveRequest[generationId=101]");
    }

    private ReplySaveResponse response() {
        return new ReplySaveResponse(15L, OffsetDateTime.parse("2026-12-28T14:00:00+09:00"));
    }

    private MockHttpServletRequestBuilder save(String body) {
        return post(URL)
                .with(jwt().jwt(token -> token.subject("1")))
                .header(KEY_HEADER, KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}
