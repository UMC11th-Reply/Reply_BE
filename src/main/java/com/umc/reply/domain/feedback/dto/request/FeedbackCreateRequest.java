package com.umc.reply.domain.feedback.dto.request;

import com.umc.reply.domain.feedback.enums.FeedbackReason;
import com.umc.reply.domain.feedback.enums.FeedbackReproduction;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;

/** 유형마다 다른 필수값은 Service에서 확인한다. 글은 앞뒤 공백을 빼고, 공백뿐이면 안 보낸 것으로 본다. */
public record FeedbackCreateRequest(
        @Schema(description = "문의 유형", example = "BUG") @NotNull(message = "문의 유형을 골라 주세요.")
                FeedbackType type,
        @Schema(description = "제목. AWKWARD가 아니면 필수", example = "설정 화면 오류", maxLength = 40)
                @CodePointLength(max = 40, message = "40자까지 쓸 수 있습니다.")
                @Pattern(regexp = STORABLE, message = "쓸 수 없는 문자가 있습니다.")
                String title,
        @Schema(description = "내용. AWKWARD가 아니면 필수", example = "설정 화면이 두 번 열립니다.", maxLength = 2000)
                @CodePointLength(max = 2000, message = "2,000자까지 쓸 수 있습니다.")
                @Pattern(regexp = STORABLE, message = "쓸 수 없는 문자가 있습니다.")
                String content,
        @Schema(description = "재현 여부. BUG만 보내고 필수", example = "YES")
                FeedbackReproduction reproduction,
        @Schema(description = "어색한 이유. AWKWARD만 보내고 필수", nullable = true) FeedbackReason reason,
        @Schema(description = "앱 버전", example = "1.0.0", maxLength = 20)
                @CodePointLength(max = 20, message = "20자까지 쓸 수 있습니다.")
                @Pattern(regexp = STORABLE, message = "쓸 수 없는 문자가 있습니다.")
                String appVersion,
        @Schema(description = "기기와 OS", example = "iPhone 16e · iOS 18.6", maxLength = 100)
                @CodePointLength(max = 100, message = "100자까지 쓸 수 있습니다.")
                @Pattern(regexp = STORABLE, message = "쓸 수 없는 문자가 있습니다.")
                String device,
        @Schema(description = "업로드가 끝난 사진 키. BUG만 3장까지, 고른 순서", example = "[]")
                List<@NotNull(message = "사진 키를 보내 주세요.") String> imageKeys) {

    /** 널 문자와 반만 남은 이모지(짝이 없는 서러게이트)는 PostgreSQL에 그대로 저장할 수 없다. */
    private static final String STORABLE = "[^\\x00\\p{Cs}]*";

    public FeedbackCreateRequest {
        title = normalize(title);
        content = normalize(content);
        appVersion = normalize(appVersion);
        device = normalize(device);
        imageKeys = imageKeys == null ? List.of() : imageKeys;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end && isBlank(value.charAt(start))) {
            start++;
        }
        while (start < end && isBlank(value.charAt(end - 1))) {
            end--;
        }
        return start == end ? null : value.substring(start, end);
    }

    /** strip()이 남기는 줄바꿈 없는 공백(U+00A0)과 U+0085도 공백으로 본다. */
    private static boolean isBlank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085';
    }
}
