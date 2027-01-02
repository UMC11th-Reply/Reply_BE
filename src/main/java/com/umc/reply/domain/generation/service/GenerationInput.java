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
        if (review == null || tone == null) throw invalid();
        review = normalize(review, 1000);
        if (review.codePointCount(0, review.length()) < 5) throw invalid();
        if (!LETTER.matcher(mask(review)).find())
            throw new BusinessException(GenerationErrorCode.NOT_REVIEW);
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

    // 같은 회원의 같은 리뷰는 별점과 말투를 바꿔도 동일하게 판정한다.
    String inputHash(long memberId) {
        return digest(memberId, "REVIEW", review);
    }

    String requestHash(long memberId) {
        return digest(memberId, "REVIEW", review, rating, tone);
    }

    String cacheHash(long memberId, String contextJson) {
        return digest(inputHash(memberId), contextJson);
    }

    private static String digest(Object... fields) {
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
