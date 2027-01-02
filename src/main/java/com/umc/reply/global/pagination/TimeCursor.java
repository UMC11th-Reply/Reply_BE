package com.umc.reply.global.pagination;

import com.umc.reply.global.exception.InvalidInputException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 최신순 목록에서 마지막으로 보낸 줄의 위치. 시각이 같아도 빠지거나 겹치지 않게 번호를 함께 담는다. */
public record TimeCursor(Instant time, long id) {

    /** 첫 페이지. 모든 줄보다 뒤의 시각이다. */
    private static final TimeCursor START =
            new TimeCursor(Instant.parse("9999-12-31T00:00:00Z"), Long.MAX_VALUE);

    private static final Pattern FORMAT = Pattern.compile("(\\d{1,17})_(\\d{1,18})");

    /** 안 보냈으면 첫 페이지로 본다. */
    public static TimeCursor decode(String cursor) {
        if (cursor == null) {
            return START;
        }
        Matcher matcher = FORMAT.matcher(decodeBase64(cursor));
        if (!matcher.matches()) {
            throw invalid();
        }
        return new TimeCursor(
                Instant.EPOCH.plus(Long.parseLong(matcher.group(1)), ChronoUnit.MICROS),
                Long.parseLong(matcher.group(2)));
    }

    /** 앱은 내용을 해석하지 않고 다음 요청에 그대로 보낸다. */
    public String encode() {
        String value = ChronoUnit.MICROS.between(Instant.EPOCH, time) + "_" + id;
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.US_ASCII));
    }

    private static String decodeBase64(String cursor) {
        try {
            return new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.US_ASCII);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static InvalidInputException invalid() {
        return new InvalidInputException("cursor", "받은 nextCursor를 그대로 보내 주세요.");
    }
}
