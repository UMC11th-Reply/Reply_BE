package com.umc.reply.domain.reply.service.command;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 키보드가 가리지 못한 개인정보를 저장하기 전에 한 번 더 지운다.
 *
 * <p>평범한 후기를 지우지 않도록 형식이 분명한 것만 찾는다. 자유롭게 쓴 이름이나 주소까지 모두 찾지는 못한다.
 */
final class ReviewSanitizer {

    private static final int MAX_LENGTH = 1000;

    /** '예시로 12주문했는데', '예시로 12만 적었어요' 같은 주소는 지우도록 단위 뒤의 글자까지 맞는지 본다. */
    private static final String AMOUNT =
            "[십백천만억]+\\h?(?:\\d|원|명|개|번|정도|넘)"
                    + "|,\\d{3}\\h?원"
                    + "|[주달](?:[간년째뒤후전만에]|동안|정도|(?![가-힣]))"
                    + "|프로(?![가-힣])";

    /** '친구 서비스로 2개'처럼 수를 세는 말이 붙어 있으면 주소로 보지 않는다. */
    private static final String NOT_COUNT =
            "(?![\\d-]|"
                    + AMOUNT
                    + "|\\h?(?:개|번(?![지길])|퍼센트)|분|시|명|점|원|잔|인분|회|일|월|년|초|배|가지|마리|병|캔"
                    + "|그릇|세트|박스|판|조각|[kKcCmMgG%])";

    private static final String REGION = "(?:[가-힣]{1,10}[시도군구]\\s+)";

    /** '다시 바로 10,000원'의 '바로'처럼 '로'나 '리'로 끝나도 길이나 동네 이름이 아닌 말 */
    private static final String NOT_PLACE =
            "(?!(?:바로|별로|앞으로|따로|서로|새로|그대로|제대로|빨리|미리|멀리|우리)(?![가-힣]))";

    private static final String ROAD = "[가-힣\\d]{1,15}(?:로|길)\\h*(?:\\d{1,4}번?길\\h*)?";
    private static final String LOT = "[가-힣]{1,10}(?:동|읍|면|리)\\h*";
    private static final String NUMBER = "\\d{1,4}(?:-\\d{1,4})?(?:번지)?";

    private static final List<Pattern> PERSONAL_INFORMATION =
            List.of(
                    // 이메일
                    Pattern.compile("\\h*[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+"),
                    // 전화번호와 안심번호
                    Pattern.compile(
                            "\\h*(?<!\\d)(?:\\+82[-.\\h]?0?|0)(?:1[016-9]|2|[3-6][1-5]|70|50\\d?)"
                                    + "[-.\\h]{0,3}\\d{3,4}[-.\\h]{0,3}\\d{4}(?!\\d)"),
                    // 주문번호
                    Pattern.compile("\\h*주문\\h*번호[은는이가]?\\s*[:：#]?\\s*#?[A-Za-z_-]*\\d[\\w-]*"),
                    // 닉네임이라고 적은 이름
                    Pattern.compile("\\h*닉네임\\h*[:：]\\s*[^\\s,.!?]+"),
                    // 주소라고 적은 글
                    Pattern.compile("\\h*주소\\h*[:：][^,.!?\\v]*"),
                    // 도로명 주소와 지번 주소
                    Pattern.compile(
                            "\\h*(?<![가-힣])"
                                    + REGION
                                    + "+"
                                    + NOT_PLACE
                                    + "(?:"
                                    + ROAD
                                    + "|"
                                    + LOT
                                    + ")"
                                    + NUMBER
                                    + NOT_COUNT),
                    // 지역 이름이 없어도 번길이나 번지까지 적은 주소
                    Pattern.compile(
                            "\\h*[가-힣\\d]{1,15}(?:로|길)\\h*\\d{1,4}번길\\h*\\d{1,4}(?:-\\d{1,4})?"
                                    + "|\\h*[가-힣]{1,10}동\\h*\\d{1,4}(?:-\\d{1,4})?번지"),
                    // 동과 호수
                    Pattern.compile("[\\h,]*(?<!\\d)\\d{1,4}\\h*동\\h*\\d{1,4}\\h*호"));

    /** 가게 사람이나 가족을 부르는 말과 '아님'은 남긴다. */
    private static final Pattern NICKNAME =
            Pattern.compile(
                    "(?<![\\p{L}\\d_*])"
                            + "(?!(?:큰?(?:형|누|스)|따|아드|며느|하느|하나|신부|신랑|임금|공주|왕자|도련|해|달|아)님)"
                            + "[\\p{L}\\d_*]+"
                            + "(?<!고객|손|사장|점장|점주|원장|관장|실장|팀장|부장|과장|대표|매니저|직원|알바|알바생|기사|라이더"
                            + "|셰프|쉐프|주방장|주인|이모|삼촌|선생|스승|강사|코치|트레이너|디자이너|부모|어머|아버|할머"
                            + "|할아버|장모|사모|[거건게것뿐]아|장난아)님");

    private ReviewSanitizer() {}

    /** 리뷰가 없으면 null을 그대로 돌려준다. */
    static String sanitize(String review) {
        if (review == null) {
            return null;
        }
        // 자모가 나뉜 한글도 같은 규칙으로 찾는다.
        String sanitized = Normalizer.normalize(review, Normalizer.Form.NFC);
        for (Pattern pattern : PERSONAL_INFORMATION) {
            sanitized = pattern.matcher(sanitized).replaceAll("");
        }
        sanitized = NICKNAME.matcher(sanitized).replaceAll("고객님");
        return truncate(sanitized);
    }

    /** 닉네임을 '고객님'으로 바꾸면 길어질 수 있다. */
    private static String truncate(String text) {
        return text.codePointCount(0, text.length()) <= MAX_LENGTH
                ? text
                : text.substring(0, text.offsetByCodePoints(0, MAX_LENGTH));
    }
}
