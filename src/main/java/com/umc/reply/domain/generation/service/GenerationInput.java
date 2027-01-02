package com.umc.reply.domain.generation.service;

import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.GenerationErrorCode;
import com.umc.reply.domain.generation.port.ReplyModel.Cause;
import com.umc.reply.domain.generation.port.ReplyModel.Situation;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

record GenerationInput(
        UUID key,
        Long source,
        String review,
        String text,
        Integer rating,
        Tone tone,
        Situation situation,
        List<Cause> causes) {
    private static final Pattern LINKS_AND_EMAILS =
            Pattern.compile(
                    "(?i)[\\p{L}\\d_.%+-]+@[\\p{L}\\d_.-]+|(?:https?://|www\\.)\\S+|\\b[\\w.-]+\\.(?:com|net|org|kr|io)(?:/\\S*)?");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    GenerationInput {
        if ((situation == null) != (causes == null)
                || (causes != null
                        && (causes.size() > 2
                                || causes.stream().distinct().count() != causes.size())))
            throw invalid();
        if (review != null) {
            review = normalize(review, 1000);
            if (review.codePointCount(0, review.length()) < 5) throw invalid();
            if (!LETTER.matcher(mask(review)).find())
                throw new BusinessException(GenerationErrorCode.NOT_REVIEW);
        }
        if (text != null) {
            text = normalize(text, 2000);
            if (mask(text).isBlank()) throw invalid();
        }
        if (text == null && (review == null || tone == null)) throw invalid();
    }

    private static String normalize(String raw, int max) {
        if (raw.indexOf('\0') >= 0 || raw.length() > max * 4) throw invalid();
        String value = Normalizer.normalize(raw, Normalizer.Form.NFC).strip();
        if (value.isBlank() || value.codePointCount(0, value.length()) > max) throw invalid();
        return value;
    }

    static String mask(String value) {
        if (value == null) return null;
        value = Normalizer.normalize(value, Normalizer.Form.NFC);
        // 도메인만 링크로 지우면 이메일의 아이디가 남는다. 이메일과 URL을 한 번에 제거한다.
        return ToneSampleContent.redact(LINKS_AND_EMAILS.matcher(value).replaceAll(" "));
    }

    private static BusinessException invalid() {
        return new BusinessException(CommonErrorCode.INVALID_INPUT);
    }

    boolean polishing() {
        return text != null;
    }

    // 월별 중복 판정은 회원별로 정규화한 고객 리뷰를 사용한다. 독립 다듬기는 구분한다.
    String inputHash(long memberId) {
        return review != null
                ? digest(memberId, "REVIEW", review)
                : digest(memberId, "POLISH", text);
    }

    String requestHash(long memberId) {
        return requestHash(memberId, source);
    }

    // 최초 변환에는 generationId가 없으므로 같은 조건으로 원래 초안과 리뷰를 비교한다.
    String originalPolishHash(long memberId) {
        return requestHash(memberId, null);
    }

    private String requestHash(long memberId, Long generationId) {
        return polishing()
                ? digest(memberId, "POLISH", generationId, review, text)
                : digest(memberId, "REVIEW", review, rating, tone);
    }

    String cacheHash(long memberId, String contextJson) {
        // 같은 초안의 최초 변환과 다시 변환은 생성 ID에 관계없이 공유한다.
        return digest(
                polishing() ? originalPolishHash(memberId) : inputHash(memberId), contextJson);
    }

    static String digest(Object... fields) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (Object f : fields) {
                if (f != null) hash.update(f.toString().getBytes(StandardCharsets.UTF_8));
                hash.update((byte) 0);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
