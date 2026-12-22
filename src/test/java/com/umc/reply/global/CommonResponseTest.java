package com.umc.reply.global;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(CommonResponseTest.SampleController.class)
@Import({SecurityConfig.class, CommonResponseTest.SampleController.class})
class CommonResponseTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("로그인한 사용자의 정상 요청은 공통 성공 응답을 받는다")
    void success() throws Exception {
        // given
        var request = get("/test/success").with(user("owner"));

        // when & then
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data").value("ok"));
    }

    @Test
    @DisplayName("로그인하지 않으면 공통 형식의 401 응답을 받는다")
    void unauthorized() throws Exception {
        // given
        var request = get("/test/success");

        // when & then
        mockMvc.perform(request)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("BusinessException은 ErrorCode의 상태와 코드로 응답한다")
    void businessException() throws Exception {
        // given
        var request = get("/test/business-error").with(user("owner"));

        // when & then
        mockMvc.perform(request)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMON_NOT_FOUND"));
    }

    @Test
    @DisplayName("입력값 검증에 실패하면 필드별 오류를 응답한다")
    void validationError() throws Exception {
        // given
        var request =
                post("/test/validation")
                        .with(user("owner"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}");

        // when & then
        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data.name").exists());
    }

    @RestController
    static class SampleController {

        @GetMapping("/test/success")
        ApiResponse<String> success() {
            return ApiResponse.ok("ok");
        }

        @GetMapping("/test/business-error")
        ApiResponse<Void> businessError() {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }

        @PostMapping("/test/validation")
        ApiResponse<Void> validation(@Valid @RequestBody SampleRequest request) {
            return ApiResponse.ok();
        }
    }

    record SampleRequest(@NotBlank String name) {}
}
