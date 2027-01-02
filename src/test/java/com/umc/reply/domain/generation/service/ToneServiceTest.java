package com.umc.reply.domain.generation.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.umc.reply.domain.generation.dto.request.UpdateToneRequest;
import com.umc.reply.domain.generation.dto.response.ToneSampleResponse;
import com.umc.reply.domain.generation.entity.ToneProfile;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.domain.generation.repository.ToneRepository;
import com.umc.reply.domain.reply.service.query.AcceptedReplyQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ToneServiceTest {
    private final ToneRepository repository = mock(ToneRepository.class);
    private final AcceptedReplyQueryService replies = mock(AcceptedReplyQueryService.class);
    private final ToneService service = new ToneService(repository, replies);

    @Test
    void unchangedLegacySampleIsReturnedWithoutRewritingIt() {
        var saved = new ToneSampleResponse(7, "010 1234 5678");
        when(repository.samples(1)).thenReturn(List.of(saved));

        assertThat(service.updateSample(1, 7, saved.content())).isSameAs(saved);
        verify(repository).lockProfile(1);
        verify(repository, never()).updateSample(anyLong(), anyLong(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"안녕하세요 010\n1234\n5678 감사합니다!", "안녕하세요 닉네임:\u00a0예시123 감사합니다!"})
    void comparesCleanedLegacySamplesOnInsertAndUpdate(String raw) {
        var legacy = new ToneSampleResponse(7, "안녕하세요 010 1234 5678 감사합니다!");
        var other = new ToneSampleResponse(8, "반갑습니다");
        when(repository.samples(1))
                .thenReturn(List.of(new ToneSampleResponse(6, "010 0000 0000"), legacy, other));
        assertThatThrownBy(() -> service.addSample(1, raw))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.SAMPLE_DUPLICATE));
        assertThatThrownBy(() -> service.updateSample(1, 8, raw))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.SAMPLE_DUPLICATE));
        var cleaned = new ToneSampleResponse(7, "안녕하세요 감사합니다!");
        when(repository.updateSample(1, 7, cleaned.content())).thenReturn(cleaned);
        assertThat(service.updateSample(1, 7, raw)).isEqualTo(cleaned);
    }

    @Test
    void emptyUpdateIsRejectedBeforeReadingSettings() {
        assertThatThrownBy(() -> service.update(1, new UpdateToneRequest(null, null)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        verifyNoInteractions(repository, replies);
    }

    @Test
    void addingSampleDoesNotSilentlyReactivateInvalidPersonalSelection() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.PERSONAL, true));
        when(repository.samples(1)).thenReturn(List.of());
        service.addSample(1, "반갑습니다!");
        var order = inOrder(repository);
        order.verify(repository).save(1, ToneProfile.DEFAULT);
        order.verify(repository).addSample(1, "반갑습니다!");
    }

    @Test
    void newMemberStartsFriendlyWithoutExamples() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.FRIENDLY, true));
        var result = service.get(1);
        assertThat(result.selectedTone()).isEqualTo(Tone.FRIENDLY);
        assertThat(result.personalAvailable()).isFalse();
        assertThat(result.samples()).isEmpty();
    }

    @Test
    void turningOffAcceptedRepliesFallsBackUnlessDirectSamplesExist() {
        var current = new ToneProfile(Tone.PERSONAL, true);
        when(repository.lockProfile(1)).thenReturn(current);
        var patch = new UpdateToneRequest(null, false);
        assertThat(service.update(1, patch).selectedTone()).isEqualTo(Tone.FRIENDLY);
        verify(repository).save(1, new ToneProfile(Tone.FRIENDLY, false));
        when(repository.samples(1)).thenReturn(List.of(new ToneSampleResponse(7, "반갑습니다")));
        assertThat(service.update(1, patch).selectedTone()).isEqualTo(Tone.PERSONAL);
        verifyNoInteractions(replies);
    }

    @Test
    void enablingAcceptedRepliesAndSelectingPersonalUsesNewSwitch() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.FRIENDLY, false));
        when(replies.existsForMember(1)).thenReturn(true);
        var result = service.update(1, new UpdateToneRequest(Tone.PERSONAL, true));
        assertThat(result.personalAvailable()).isTrue();
        assertThat(result.samples()).isEmpty();
        assertThat(result.selectedTone()).isEqualTo(Tone.PERSONAL);
    }

    @Test
    void explicitPersonalWithoutExamplesIsRejectedAtomically() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.POLITE, true));
        assertThatThrownBy(() -> service.update(1, new UpdateToneRequest(Tone.PERSONAL, false)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.PERSONAL_UNAVAILABLE));
        verify(repository, never()).save(anyLong(), any());
    }

    @Test
    void missingAcceptedHistoryRestoresFriendlyOnRead() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.PERSONAL, true));
        assertThat(service.get(1).personalAvailable()).isFalse();
        verify(repository).save(1, new ToneProfile(Tone.FRIENDLY, true));
    }

    @Test
    void deletingLastSampleDoesNotChangeOtherTones() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.CHEERFUL, false));
        when(repository.deleteSample(1, 7)).thenReturn(true);
        service.deleteSample(1, 7);
        verify(repository, never()).save(anyLong(), any());
    }

    @Test
    void deletingLastSampleRetainsPersonalWhenHistoryExists() {
        when(repository.lockProfile(1)).thenReturn(new ToneProfile(Tone.PERSONAL, true));
        when(repository.deleteSample(1, 7)).thenReturn(true);
        when(replies.existsForMember(1)).thenReturn(true);
        service.deleteSample(1, 7);
        verify(repository, never()).save(anyLong(), any());
    }
}
