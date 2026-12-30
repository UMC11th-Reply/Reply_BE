package com.umc.reply.domain.generation.service;

import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** 직접 추가한 예시에서 전화번호와 주문번호 등 식별 가능한 표기를 저장 전에 제거한다. */
final class ToneSampleContent {
    private static final Pattern PHONE =
            Pattern.compile(
                    "(?:(?:연락처|전화번호)\\s*[:：]?\\s*)?"
                            + "(?:\\+82[-. ]?|0)(?:1[016789]|2|[3-6][1-5]|70|50\\d?)[-. ]?\\d{3,4}[-. ]?\\d{4}");
    private static final Pattern IDENTIFIER =
            Pattern.compile(
                    "(?:주문\\s*번호|닉네임)\\s*[:：#]?\\s*[\\p{L}\\d_.@+-]+"
                            + "|[\\w.+-]*@[\\p{L}\\d_.-]+"
                            + "|(?<![\\p{L}\\d_])(?!(?:고객|손|사장)님)[\\p{L}\\d_]+님");
    // '앞으로 10 번', '서비스로 2개' 같은 일반 문구와 도로명·지번을 구분한다.
    private static final Pattern ADDRESS =
            Pattern.compile(
                    "(?U)(?<![\\p{L}\\d_])(?:[가-힣]+(?:시|군|구|도)\\s+)*"
                            + "(?!앞으로\\s*\\d)[가-힣\\d]+(?:로|길|동)\\s*\\d++(?:-\\d++)?+"
                            + "(?=번지|[층호동]|입니다|으?로|에|[^\\p{L}\\d]|$)[^,\\v]*");
    private static final Pattern ADDRESS_LABEL = Pattern.compile("주소\\h*[:：][^,\\v]*");
    private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s+");

    private ToneSampleContent() {}

    static String clean(String raw) {
        String input = Normalizer.normalize(raw, Normalizer.Form.NFC).strip();
        if (input.codePointCount(0, input.length()) > 100) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String masked = PHONE.matcher(input).replaceAll(" ");
        // 이메일·닉네임에 포함된 도로명 형태의 문자열을 주소로 오인하지 않도록 먼저 처리한다.
        masked = IDENTIFIER.matcher(masked).replaceAll(" ");
        masked = ADDRESS.matcher(masked).replaceAll(" ");
        // '주소: 예시로'가 먼저 지워지면 다음 줄의 건물 번호가 남는다.
        masked = ADDRESS_LABEL.matcher(masked).replaceAll(" ");
        String content = WHITESPACE.matcher(masked).replaceAll(" ").strip();
        if (content.isEmpty()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return content;
    }
}
