package com.umc.reply.domain.admin.auth.dto;

import com.umc.reply.domain.admin.auth.service.AdminAccountService;
import org.springframework.security.core.Authentication;

public record AdminSessionResponse(boolean temp) {

    public static AdminSessionResponse of(Authentication authentication) {
        return new AdminSessionResponse(
                authentication.getAuthorities().stream()
                        .anyMatch(authority ->
                                AdminAccountService.TEMP_ADMIN.equals(authority.getAuthority())));
    }
}
