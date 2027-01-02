package com.umc.reply.domain.admin.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
class AdminAccountBootstrap implements ApplicationRunner {

    private final AdminAccountService adminAccountService;
    private final String loginId;
    private final String password;

    AdminAccountBootstrap(
            AdminAccountService adminAccountService,
            @Value("${reply.admin.initial-login-id}") String loginId,
            @Value("${reply.admin.initial-password}") String password) {
        this.adminAccountService = adminAccountService;
        this.loginId = loginId;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!loginId.isEmpty() || !password.isEmpty()) {
            adminAccountService.createFirstAccount(loginId, password);
        }
    }
}
