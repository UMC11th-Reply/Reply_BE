package com.umc.reply.domain.generation.service;

import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 직접 추가한 예시에서 전화번호와 주문번호 등 식별 가능한 표기를 저장 전에 제거한다. */
final class ToneSampleContent {
    private static final String PHONE_GROUP = "(?:1[016789]|2|[3-6][1-5]|70|50\\d?)";
    private static final String PHONE_SEPARATOR = "[\\h\\v]*+[-.]?[\\h\\v]*+";
    private static final Pattern PHONE =
            Pattern.compile(
                    "(?U:(?:연락처|전화번호|닉네임|주문\\s*번호)\\s*[:：#]?\\s*)?"
                            + "(?:\\(0"
                            + PHONE_GROUP
                            + "\\)|(?:\\+82"
                            + PHONE_SEPARATOR
                            + "|0)"
                            + PHONE_GROUP
                            + ")"
                            + PHONE_SEPARATOR
                            + "\\d{3,4}"
                            + PHONE_SEPARATOR
                            + "\\d{4}");
    private static final Pattern ADDRESS_LABEL = Pattern.compile("주소[\\h\\v]*[:：][^,\\v]*");
    private static final Pattern IDENTIFIER =
            Pattern.compile(
                    "("
                            + ADDRESS_LABEL.pattern()
                            + ")"
                            + "|(?U:(?:주문\\s*번호|닉네임)\\s*[:：#]?\\s*)[\\p{L}\\d_.@+-]+"
                            + "|[\\p{L}\\p{M}\\d_.%+-]*@[\\p{L}\\d_.-]+");
    private static final Pattern ADDRESSEE =
            Pattern.compile("(?<![\\p{L}\\d_])(?!(?:고객|손|사장|어머|아버|부모|따|아드|선생)님)[\\p{L}\\d_]+님");
    // '앞으로 10 번', '서비스로 2개' 같은 일반 문구와 도로명·지번을 구분한다.
    private static final Pattern ADDRESS =
            Pattern.compile(
                    "(?U)(?<![\\p{L}\\d_])(?:[가-힣]+(?:시|군|구|도)\\s+)*"
                            + "(?!앞으로\\s*\\d)[가-힣\\d]+(?:로|길|동)\\s*\\d++(?:-\\d++)?+"
                            + "(?!\\h*[%％]|(?:,\\d{3})+\\s*원|\\.\\d+\\h*[%％])(?=번지|[층호동]|입니다|으?로|에|[^\\p{L}\\d]|$)[^,\\v]*");
    private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s+");

    private ToneSampleContent() {}

    static String clean(String raw) {
        String input = Normalizer.normalize(raw, Normalizer.Form.NFC).strip();
        if (input.codePointCount(0, input.length()) > 100) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String content = redact(input);
        if (content.isEmpty()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return content;
    }

    static String redact(String input) {
        // 주소 패턴이 다음 줄의 일반 문장까지 지우지 않도록 줄바꿈은 모든 검사가 끝난 뒤에 합친다.
        String previous;
        do {
            previous = input;
            input = redactOnce(previous);
        } while (!input.equals(previous));
        return WHITESPACE.matcher(input).replaceAll(" ").strip();
    }

    private static String redactOnce(String input) {
        String masked = PHONE.matcher(input).replaceAll(" ");
        // 주소 라벨 안의 '닉네임'은 식별자가 아니다. 다음 줄을 소비하지 않고 주소 검사까지 보존한다.
        masked =
                IDENTIFIER
                        .matcher(masked)
                        .replaceAll(match ->
                                match.group(1) == null
                                        ? " "
                                        : Matcher.quoteReplacement(match.group()));
        masked = ADDRESS.matcher(masked).replaceAll(" ");
        // '주소: 예시로'가 먼저 지워지면 다음 줄의 건물 번호가 남는다.
        masked = ADDRESS_LABEL.matcher(masked).replaceAll(" ");
        // '예시님로' 같은 도로명을 보존한 채 주소를 검사한 후 호칭을 제거한다.
        return ADDRESSEE.matcher(masked).replaceAll(" ");
    }
}
