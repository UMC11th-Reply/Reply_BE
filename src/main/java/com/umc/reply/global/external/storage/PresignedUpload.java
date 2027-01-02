package com.umc.reply.global.external.storage;

import java.time.Instant;

public record PresignedUpload(String url, Instant expiresAt) {}
