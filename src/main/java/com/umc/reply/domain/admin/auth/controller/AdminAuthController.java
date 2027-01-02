package com.umc.reply.domain.admin.auth.controller;

import com.umc.reply.domain.admin.auth.dto.AdminSessionResponse;
import com.umc.reply.domain.admin.auth.dto.ChangePasswordRequest;
import com.umc.reply.domain.admin.auth.dto.CsrfResponse;
import com.umc.reply.domain.admin.auth.service.AdminAccountService;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/auth")
public class AdminAuthController {

    private final AdminAccountService adminAccountService;

    @GetMapping("/csrf")
    public ApiResponse<CsrfResponse> csrf(CsrfToken csrf) {
        return ApiResponse.ok(new CsrfResponse(csrf.getHeaderName(), csrf.getToken()));
    }

    @GetMapping("/session")
    public ApiResponse<AdminSessionResponse> session(Authentication authentication) {
        return ApiResponse.ok(AdminSessionResponse.of(authentication));
    }

    @PostMapping("/password")
    public ApiResponse<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest body,
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response) {
        adminAccountService.changeTemporaryPassword(authentication.getName(), body.newPassword());
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return ApiResponse.ok();
    }
}
