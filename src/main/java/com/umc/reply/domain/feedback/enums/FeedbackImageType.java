package com.umc.reply.domain.feedback.enums;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 버그 신고에 첨부할 수 있는 사진 형식. */
@Getter
@RequiredArgsConstructor
public enum FeedbackImageType {
    JPG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    HEIC("image/heic", "heic");

    private final String contentType;
    private final String extension;

    public static Optional<FeedbackImageType> find(String contentType) {
        return Arrays.stream(values())
                .filter(type -> type.contentType.equals(contentType))
                .findFirst();
    }
}
