package com.umc.reply.domain.reply.service.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReviewSanitizerTest {

    @ParameterizedTest
    @DisplayName("전화번호, 이메일, 주문번호, 주소를 지우고 닉네임은 '고객님'으로 바꾼다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    연락 주세요 010-0000-0000                          | 연락 주세요
                    번호는 01000000000 이에요                          | 번호는 이에요
                    +82 10-0000-0000 로 전화 주세요                    | 로 전화 주세요
                    안심번호 0507-0000-0000입니다                      | 안심번호입니다
                    02 000 0000으로 전화했어요                         | 으로 전화했어요
                    메일은 owner@example.com 이에요                    | 메일은 이에요
                    주문번호: AB-12345 음식이 식었어요                  | 음식이 식었어요
                    주문 번호는 12345 이고 누락됐어요                   | 이고 누락됐어요
                    닉네임: 예시123 포장이 좋아요                       | 포장이 좋아요
                    주소: 예시로 17 배달 부탁해요. 맛있어요              | . 맛있어요
                    서울시 예시구 예시로 123 인데 안 왔어요              | 인데 안 왔어요
                    예시도 예시시 예시길 45 도착이 늦었어요             | 도착이 늦었어요
                    예시구 예시로 12 배달이 빨라요                     | 배달이 빨라요
                    서울시 예시구 예시대로12길 34-5, 101동 203호 배달    | 배달
                    예시시 예시동 12-3번지에 배달됐어요                  | 에 배달됐어요
                    101동 203호 앞에 두셨어요                          | 앞에 두셨어요
                    예시로 123번길 45 배달이 늦어요                     | 배달이 늦어요
                    예시동 123번지로 왔어요                            | 로 왔어요
                    예시님이 추천했어요                                | 고객님이 추천했어요
                    예**님 또 올게요                                  | 고객님 또 올게요
                    예시스님과 예시아님이 추천했어요                     | 고객님과 고객님이 추천했어요
                    010-0000-0000                                   | ''
                    """)
    void personalInformation(String review, String expected) {
        // when
        String sanitized = ReviewSanitizer.sanitize(review);

        // then
        assertThat(sanitized.strip()).isEqualTo(expected);
        assertThat(ReviewSanitizer.sanitize(sanitized)).isEqualTo(sanitized);
    }

    @ParameterizedTest
    @DisplayName("주소 뒤에 금액이나 기간의 단위와 글자가 같은 말이 와도 주소를 지운다")
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    예시구 예시로 12 주차가 불편해요        | 주차가 불편해요
                    예시구 예시로 12 주문했는데 안 왔어요    | 주문했는데 안 왔어요
                    예시구 예시로 12주문했는데 안 왔어요     | 주문했는데 안 왔어요
                    예시구 예시로 12로 주세요              | 로 주세요
                    예시구 예시로 12 천천히 와 주세요       | 천천히 와 주세요
                    예시구 예시로 12 만나서 받았어요        | 만나서 받았어요
                    예시구 예시로 12만 적었어요            | 만 적었어요
                    예시구 예시로 12 달려와 주셨어요        | 달려와 주셨어요
                    예시구 예시로 12달라고 했어요          | 달라고 했어요
                    예시구 예시로 12 프로답게 배달했어요     | 프로답게 배달했어요
                    예시시 예시동 12-3 주말에 왔어요       | 주말에 왔어요
                    다시 서울시 예시구 예시로 12 배달       | 배달
                    다시 예시로 12 배달                  | 배달
                    예시구 바로길 12 배달                | 배달
                    예시구 예시로 12,101동 203호 배달     | 배달
                    """)
    void addressBeforeSimilarWord(String review, String expected) {
        assertThat(ReviewSanitizer.sanitize(review).strip()).isEqualTo(expected);
    }

    @ParameterizedTest
    @DisplayName("개인정보가 아닌 후기는 그대로 둔다")
    @ValueSource(
            strings = {
                "포장이 아쉬웠어요.\n그래도  맛있어요 😊",
                "앞으로 10번도 더 올게요!",
                "맛도 별로 1점 드려요",
                "친구 서비스로 2개 더 주셨어요",
                "혹시 바로 10분 안에 되나요?",
                "역시 세트로 2-3개 시켜야 해요",
                "위로 2층까지 올라와 주셨어요",
                "세로 10-20센치, 동네 맛집 1번지예요",
                "배달 기사님과 사장님이 친절해요. 고객님 응대 최고",
                "알바생님도 직원님도 손님도 좋아요",
                "원장님, 점주님, 디자이너님 모두 친절해요",
                "형님이랑 큰스님도 드셨어요",
                "맛없는 건 아님. 장난아님",
                "주문번호 확인도 안 하고 보냈어요",
                "주소를 잘못 봤대요",
                "12,000원인데 2026-12-28에 1시간 30분 걸렸어요",
                "그래도 바로 3만원 환불해 주셨어요",
                "그래도 바로 3만 5천 원 돌려주셨어요",
                "역시 별로 2천원 값도 못해요",
                "그래도 별로 1만 원짜리 맛은 아니에요",
                "다시 바로 5백원 깎아 주셨어요",
                "그래도 앞으로 2주 뒤에 또 갈게요",
                "그래도 앞으로 2주에 한 번은 올게요",
                "다시 우리 3주년에 시킬게요",
                "다시 바로 2달 뒤에 올게요",
                "다시 바로 10퍼센트 할인",
                "다시 바로 10 퍼센트 할인",
                "다시 바로 10프로 할인",
                "다시 바로 10,000원 환불",
                "포장도 서비스로 10,000원어치 주셨어요",
                "다시 바로 3 시간 뒤에 왔어요",
                "그래도 앞으로 2주마다 올게요",
                "맛도 별로 3.5점 드려요",
                "다시 바로 5층으로 오셨어요",
                "다시 빨리 20 분 만에 왔어요"
            })
    void ordinaryReview(String review) {
        assertThat(ReviewSanitizer.sanitize(review)).isEqualTo(review);
    }

    @Test
    @DisplayName("리뷰가 없으면 null을 그대로 돌려준다")
    void noReview() {
        assertThat(ReviewSanitizer.sanitize(null)).isNull();
    }

    @Test
    @DisplayName("자모가 나뉜 한글로 써도 지운다")
    void decomposedHangul() {
        // given
        String review = Normalizer.normalize("주문번호 12345 맛있어요", Normalizer.Form.NFD);

        // when & then
        assertThat(ReviewSanitizer.sanitize(review)).isEqualTo(" 맛있어요");
    }

    @Test
    @DisplayName("닉네임을 바꿔 길어지면 이모지를 쪼개지 않고 1,000자로 자른다")
    void truncate() {
        // given
        String review = "김님 " + "😀".repeat(997);

        // when
        String sanitized = ReviewSanitizer.sanitize(review);

        // then
        assertThat(review.codePointCount(0, review.length())).isEqualTo(1000);
        assertThat(sanitized).isEqualTo("고객님 " + "😀".repeat(996));
    }
}
