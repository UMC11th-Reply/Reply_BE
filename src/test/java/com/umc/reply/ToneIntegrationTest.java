package com.umc.reply;

import static org.assertj.core.api.Assertions.*;

import com.umc.reply.domain.generation.dto.request.UpdateToneRequest;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.domain.generation.service.ToneService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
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
