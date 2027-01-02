package com.umc.reply.domain.generation.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.umc.reply.domain.generation.dto.request.UpdateToneRequest;
import com.umc.reply.domain.generation.dto.response.ToneResponse;
import com.umc.reply.domain.generation.dto.response.ToneSampleResponse;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.domain.generation.service.ToneService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.security.SecurityConfig;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ToneController.class)
@Import(SecurityConfig.class)
class ToneControllerTest {
    private static final String BASE = "/api/v1/tones/me";
    @Autowired MockMvc mvc;
    @MockitoBean ToneService service;

    @Test
    void requiresMemberIdentity() throws Exception {
        mvc.perform(get(BASE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
        mvc.perform(get(BASE).with(user("unknown"))).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void settingsComeFromLoggedInMember() throws Exception {
        when(service.get(7)).thenReturn(new ToneResponse(Tone.FRIENDLY, true, false, List.of()));
        mvc.perform(get(BASE).param("memberId", "2").with(user("7")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selectedTone").value("FRIENDLY"))
                .andExpect(jsonPath("$.data.personalAvailable").value(false))
                .andExpect(jsonPath("$.data.samples").isEmpty());
    }

    @Test
    void updatesOnlySwitchAndAcceptsFalse() throws Exception {
        when(service.update(7, new UpdateToneRequest(null, false)))
                .thenReturn(new ToneResponse(Tone.SIMPLE, false, false, List.of()));
        mvc.perform(
                        patch(BASE)
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"useAcceptedReplies\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.useAcceptedReplies").value(false))
                .andExpect(jsonPath("$.data.selectedTone").value("SIMPLE"));
    }

    @Test
    void unavailablePersonalToneReturnsConflict() throws Exception {
        when(service.update(7, new UpdateToneRequest(Tone.PERSONAL, null)))
                .thenThrow(new BusinessException(ToneErrorCode.PERSONAL_UNAVAILABLE));
        mvc.perform(
                        patch(BASE)
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"selectedTone\":\"PERSONAL\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TONE_PERSONAL_UNAVAILABLE"));
    }

    @Test
    void invalidValuesReturnCommonError() throws Exception {
        mvc.perform(
                        patch(BASE)
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"selectedTone\":\"SHORT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        mvc.perform(
                        post(BASE + "/samples")
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete(BASE + "/samples/0").with(user("7"))).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void patchSampleUsesPrincipalAndReturnsEditedSample() throws Exception {
        when(service.updateSample(7, 3, "감사합니다")).thenReturn(new ToneSampleResponse(3, "감사합니다"));
        mvc.perform(
                        patch(BASE + "/samples/3")
                                .param("memberId", "2")
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"감사합니다\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(3))
                .andExpect(jsonPath("$.data.content").value("감사합니다"));
    }

    @Test
    void patchSampleRejectsInvalidInputBeforeCallingService() throws Exception {
        mvc.perform(
                        patch(BASE + "/samples/3")
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        mvc.perform(
                        patch(BASE + "/samples/0")
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"감사합니다\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        patch(BASE + "/samples/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"감사합니다\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void createAndDeleteSample() throws Exception {
        when(service.addSample(7, "고맙습니다")).thenReturn(new ToneSampleResponse(3, "고맙습니다"));
        mvc.perform(
                        post(BASE + "/samples")
                                .with(user("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"고맙습니다\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(3));
        mvc.perform(delete(BASE + "/samples/3").with(user("7")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(service).deleteSample(7, 3);
    }

    @Test
    void hidesOwnershipOfMissingSample() throws Exception {
        doThrow(new BusinessException(ToneErrorCode.SAMPLE_NOT_FOUND))
                .when(service)
                .deleteSample(7, 3);
        mvc.perform(delete(BASE + "/samples/3").with(user("7")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TONE_SAMPLE_NOT_FOUND"));
    }
}
