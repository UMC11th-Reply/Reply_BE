package com.umc.reply.domain.generation.service;

import static org.assertj.core.api.Assertions.*;

import com.umc.reply.global.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ToneSampleContentTest {
    @Test
    void acceptsHundredCharactersIncludingSupplementaryCharacters() {
        String content = "감".repeat(99) + "🙂";
        assertThat(ToneSampleContent.clean(content)).isEqualTo(content);
        assertThatThrownBy(() -> ToneSampleContent.clean(content + "요"))
                .isInstanceOf(BusinessException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "   ",
                "010-0000-0000",
                "닉네임: 예시123",
                "주문번호 ABC-001",
                "주소: 예시로 17",
                "연락처 010 0000 0000",
                "owner@example.com"
            })
    void rejectsBlankOrOnlyPersonalInformation(String content) {
        assertThatThrownBy(() -> ToneSampleContent.clean(content))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void removesIdentifiersButKeepsTheReply() {
        assertThat(ToneSampleContent.clean("예시님 주문번호: 12345 감사합니다. 010-0000-0000"))
                .isEqualTo("감사합니다.");
        assertThat(ToneSampleContent.clean("고객님 또 뵙겠습니다!")).isEqualTo("고객님 또 뵙겠습니다!");
    }
}
