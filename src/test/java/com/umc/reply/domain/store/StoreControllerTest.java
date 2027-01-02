package com.umc.reply.domain.store;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.umc.reply.domain.store.controller.StoreController;
import com.umc.reply.domain.store.dto.response.StoreResponse;
import com.umc.reply.domain.store.service.command.StoreCommandService;
import com.umc.reply.domain.store.service.query.StoreQueryService;
import com.umc.reply.global.security.SecurityConfig;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(StoreController.class)
@Import(SecurityConfig.class)
class StoreControllerTest {

    private static final String URL = "/api/v1/stores/me";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private StoreQueryService storeQueryService;
    @MockitoBean private StoreCommandService storeCommandService;

    @Test
    @DisplayName("로그인하지 않으면 가게 정보를 볼 수 없다")
    void unauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @ParameterizedTest
    @DisplayName("글자 수나 형식이 틀리면 틀린 칸을 알려준다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    {"name":"   "}                          | name
                    {"name":"123456789012345678901"}        | name
                    {"reviewApps":["BAEMIN","BAEMIN"]}      | reviewApps
                    {"reviewApps":[null]}                   | reviewApps[0]
                    {"menus":["라떼"," "]}                  | menus[1]
                    {"menus":[null]}                        | menus[0]
                    {"menus":["123456789012345678901"]}     | menus[0]
                    {"contact":"010 1234"}                  | contact
                    {"contact":"123456789012345"}           | contact
                    {"rewardPolicy":"123456789012345678901234567890123456789012345678901"} | rewardPolicy
                    {"bannedWords":["1234567890123456"]}    | bannedWords[0]
                    {"name":"가\\u0000게"}                 | name
                    {"rewardPolicy":"가\\u0000"}           | rewardPolicy
                    {"menus":["라떼","가\\u0000"]}         | menus[1]
                    {"bannedWords":["가\\u0000"]}          | bannedWords[0]
                    {"rewardPolicy":"가\\uD83D"}           | rewardPolicy
                    {"name":"\\uDE00가"}                   | name
                    """)
    void invalidField(String body, String field) throws Exception {
        mockMvc.perform(patchStore(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(jsonPath("$.data['" + field + "']").isNotEmpty());
        verifyNoInteractions(storeCommandService);
    }

    @ParameterizedTest
    @DisplayName("없는 업종이나 앱, 숫자를 보내면 400 응답을 받는다")
    @ValueSource(
            strings = {
                "{\"category\":\"BAKERY\"}",
                "{\"category\":0}",
                "{\"category\":\"0\"}",
                "{\"category\":\"\"}",
                "{\"reviewApps\":[\"INSTAGRAM\"]}",
                "{\"reviewApps\":[0]}"
            })
    void unknownEnum(String body) throws Exception {
        mockMvc.perform(patchStore(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("글자 수가 딱 한도이면 통과한다")
    void maxLength() throws Exception {
        // given
        given(storeCommandService.updateMyStore(eq(1L), any()))
                .willReturn(
                        new StoreResponse(
                                null, null, List.of(), List.of(), null, null, List.of(), true));
        String body =
                """
                {"name":"%s","contact":"%s","rewardPolicy":"%s","menus":["%s"],"bannedWords":["%s"]}
                """
                        .formatted(
                                "😀".repeat(20),
                                "1".repeat(14),
                                "가".repeat(50),
                                "가".repeat(20),
                                "가".repeat(15));

        // when & then
        mockMvc.perform(patchStore(body)).andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder patchStore(String body) {
        return patch(URL)
                .with(jwt().jwt(token -> token.subject("1")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}
