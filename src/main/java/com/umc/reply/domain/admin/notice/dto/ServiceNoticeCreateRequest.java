package com.umc.reply.domain.admin.notice.dto;

import com.umc.reply.global.validation.StorableText;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;

public record ServiceNoticeCreateRequest(
        @NotBlank @StorableText @CodePointLength(max = 100) String title,
        @NotBlank @StorableText @CodePointLength(max = 255) String description) {

    public ServiceNoticeCreateRequest {
        title = title == null ? null : title.strip();
        description = description == null ? null : description.strip();
    }
}
