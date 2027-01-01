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
                "연락처: 010 - 1234 - 5678",
                "(010) 1234-5678",
                "010\n1234\n5678",
                "닉네임: 예시123",
                "닉네임:\n예시123",
                "주문번호\nAB-123",
                "예시로\n123",
                "주소: 예시로\n123",
                "주문번호 ABC-001",
                "주소: 예시로 17",
                "서울시 예시구 예시님로 123 감사합니다",
                "연락처 010 0000 0000",
                "owner@예시로123.com",
                "홍길동@example.com",
                "owner@example.com"
            })
    void rejectsBlankOrOnlyPersonalInformation(String content) {
        assertThatThrownBy(() -> ToneSampleContent.clean(content))
                .isInstanceOf(BusinessException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "앞으로 10번도 더 방문해 주세요!",
                "감사합니다! 앞으로 10번도 더 방문해 주세요!",
                "서비스로 2개 더 드렸어요.",
                "앞으로 10 번 더 방문해 주세요!"
            })
    void keepsOrdinaryPhrasesWithNumbers(String content) {
        assertThat(ToneSampleContent.clean(content)).isEqualTo(content);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "서울시 예시구 예시로 123",
                "예시로 123",
                "서울시 예시구 예시님로 123",
                "예시님길 32-1",
                "주소: 닉네임",
                "주소: 주문번호",
                "예시로\n123",
                "서울시\r\n예시구 예시길\r\n34-5",
                "주소: 예시로\n123",
                "예시로12길 34-5 101동 203호",
                "예시동 12번지",
                "예시길 23에 위치합니다.",
                "주소: 예시로 17",
                "주소\n: 서울시 예시구 예시로 123",
                "주소\r\n： 서울시 예시구 예시로 123"
            })
    void removesAddressButKeepsFollowingSentence(String address) {
        assertThat(ToneSampleContent.clean(address + "\n감사합니다!")).isEqualTo("감사합니다!");
    }

    @Test
    void removesPhoneAcrossLinesAndKeepsTheCleanedTextStable() {
        String content = ToneSampleContent.clean("안녕하세요 010\n1234\n5678 감사합니다!");
        assertThat(content).isEqualTo("안녕하세요 감사합니다!");
        assertThat(ToneSampleContent.clean(content)).isEqualTo(content);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"닉네임: (010)1234-5678", "주문 번호# 010 - 1234 - 5678", "닉네임:\n(02)123-4567"})
    void removesTheLabelWithPhoneWithoutConsumingNextSentence(String identifier) {
        assertThat(ToneSampleContent.clean(identifier + "\n감사합니다")).isEqualTo("감사합니다");
    }

    @Test
    void keepsOrdinaryPhraseAcrossLineBreak() {
        assertThat(ToneSampleContent.clean("앞으로\n10 번")).isEqualTo("앞으로 10 번");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "owner@예시로123.com",
                "홍길동@example.com",
                "닉네임: 홍길동123",
                "닉네임:\u00a0예시123",
                "주문\u2003번호:\u202fABC",
                "주문번호: 예시로123"
            })
    void removesIdentifiersContainingAddressLikeText(String identifier) {
        assertThat(ToneSampleContent.clean(identifier + " 감사합니다!")).isEqualTo("감사합니다!");
    }

    @Test
    void removesIdentifiersButKeepsTheReply() {
        assertThat(ToneSampleContent.clean("예시님 주문번호: 12345 감사합니다. 010-0000-0000"))
                .isEqualTo("감사합니다.");
        assertThat(ToneSampleContent.clean("고객님 또 뵙겠습니다!")).isEqualTo("고객님 또 뵙겠습니다!");
    }
}
