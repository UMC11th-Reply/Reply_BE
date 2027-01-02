package com.umc.reply.domain.admin.notice.dto;

import java.time.Instant;

public record ServiceNoticeResponse(
        long id, String title, String description, Instant createdAt, long recipients) {}
