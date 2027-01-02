package com.umc.reply;

import static org.assertj.core.api.Assertions.*;

import com.umc.reply.domain.generation.dto.request.UpdateToneRequest;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.domain.generation.service.ToneService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
@Sql("/tone-fixture.sql")
class ToneIntegrationTest {
    @Autowired private ToneService service;
    @Autowired private JdbcClient jdbc;

    @Test
    void rejectsDuplicatesAfterCleaningOnlyWithinOneMember() {
        service.addSample(1, "감사합니다 또 뵐게요!");
        assertThatThrownBy(() -> service.addSample(1, "예시님  감사합니다\n또 뵐게요!"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode().getCode())
                                        .isEqualTo("TONE_SAMPLE_DUPLICATE"));
        assertThat(service.get(1).samples()).hasSize(1);
        assertThat(service.addSample(2, "감사합니다 또 뵐게요!").content()).isEqualTo("감사합니다 또 뵐게요!");
    }

    @Test
    void editingPreservesIdentityOrderAndSelectionAndAllowsUnchangedContent() {
        var first = service.addSample(1, "감사합니다!");
        var second = service.addSample(1, "또 만나요!");
        service.update(1, new UpdateToneRequest(Tone.PERSONAL, false));
        var edited = service.updateSample(1, first.id(), "예시님  늘  고맙습니다!");
        assertThat(edited.id()).isEqualTo(first.id());
        assertThat(edited.content()).isEqualTo("늘 고맙습니다!");
        assertThat(service.updateSample(1, first.id(), "늘 고맙습니다!")).isEqualTo(edited);
        assertThat(service.get(1).samples()).containsExactly(second, edited);
        assertThat(service.get(1).selectedTone()).isEqualTo(Tone.PERSONAL);
    }

    @Test
    void invalidOrConflictingEditsLeaveOriginalIntact() {
        var first = service.addSample(1, "감사합니다!");
        var second = service.addSample(1, "또 만나요!");
        assertThatThrownBy(() -> service.updateSample(1, first.id(), "또  만나요!"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.SAMPLE_DUPLICATE));
        for (String invalid : List.of("010-1234-5678", "가".repeat(101))) {
            assertThatThrownBy(() -> service.updateSample(1, first.id(), invalid))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            e ->
                                    assertThat(e.getErrorCode())
                                            .isEqualTo(CommonErrorCode.INVALID_INPUT));
        }
        assertThatThrownBy(() -> service.updateSample(2, first.id(), "수정 시도"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.SAMPLE_NOT_FOUND));
        assertThatThrownBy(() -> service.updateSample(1, 999, "또 만나요!"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.SAMPLE_NOT_FOUND));
        assertThat(service.get(1).samples()).containsExactly(second, first);
    }

    @Test
    void capsDirectSamplesOnlyAndFreesSlotOnDelete() {
        jdbc.sql("INSERT INTO reply VALUES (8,11,'예시 1')").update();
        for (int i = 1; i <= 20; i++) service.addSample(1, "예시 " + i);
        assertThatThrownBy(() -> service.addSample(1, "예시 21"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode().getCode())
                                        .isEqualTo("TONE_SAMPLE_LIMIT_EXCEEDED"));
        var samples = service.get(1).samples();
        assertThat(samples).hasSize(20);
        assertThat(service.updateSample(1, samples.getLast().id(), "수정한 예시").content())
                .isEqualTo("수정한 예시");
        service.deleteSample(1, samples.getFirst().id());
        service.addSample(1, "예시 21");
        assertThat(service.get(1).samples()).hasSize(20);
    }

    @Test
    void savesOnlyCleanSamplesNewestFirstAndRestoresDefault() {
        var first = service.addSample(1, "예시님 감사합니다!");
        var second = service.addSample(1, "또 뵙겠습니다!");
        var updated = service.update(1, new UpdateToneRequest(Tone.PERSONAL, false));
        assertThat(updated.samples()).containsExactly(second, first);
        assertThat(first.content()).isEqualTo("감사합니다!");
        assertThat(service.get(2).samples()).isEmpty();
        service.deleteSample(1, second.id());
        assertThat(service.get(1).selectedTone()).isEqualTo(Tone.PERSONAL);
        service.deleteSample(1, first.id());
        assertThat(service.get(1).selectedTone()).isEqualTo(Tone.FRIENDLY);
        assertThat(service.get(1).useAcceptedReplies()).isFalse();
        assertThat(
                        jdbc.sql("SELECT selected_tone FROM tone_profile WHERE member_id = 1")
                                .query(String.class)
                                .single())
                .isEqualTo("FRIENDLY");
    }

    @Test
    void onlyOwnAcceptedRepliesCountAndSwitchDoesNotDeleteHistory() {
        jdbc.sql("INSERT INTO reply VALUES (8,11,'다음에 또 뵐게요!')").update();
        assertThat(service.get(2).personalAvailable()).isFalse();
        var personal = service.update(1, new UpdateToneRequest(Tone.PERSONAL, null));
        assertThat(personal.samples()).isEmpty();
        assertThat(service.update(1, new UpdateToneRequest(null, false)).selectedTone())
                .isEqualTo(Tone.FRIENDLY);
        assertThat(
                        service.update(1, new UpdateToneRequest(Tone.PERSONAL, true))
                                .personalAvailable())
                .isTrue();
        jdbc.sql("DELETE FROM reply WHERE id = 8").update();
        assertThat(service.get(1).selectedTone()).isEqualTo(Tone.FRIENDLY);
    }

    @Test
    void anotherMembersSampleCannotBeDeleted() {
        var sample = service.addSample(1, "고맙습니다!");
        assertThatThrownBy(() -> service.deleteSample(2, sample.id()))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode())
                                        .isEqualTo(ToneErrorCode.SAMPLE_NOT_FOUND));
        assertThat(service.get(1).samples()).containsExactly(sample);
    }

    @Test
    void missingMemberCannotCreateSamples() {
        assertThatThrownBy(() -> service.addSample(99, "반갑습니다!"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UNAUTHORIZED));
    }
}
