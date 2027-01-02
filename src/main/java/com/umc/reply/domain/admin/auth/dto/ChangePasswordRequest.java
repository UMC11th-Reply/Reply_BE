package com.umc.reply.domain.admin.auth.dto;

import com.umc.reply.global.validation.StorableText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(@NotBlank @Size(max = 72) @StorableText String newPassword) {}
