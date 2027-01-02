package com.umc.reply.domain.admin.auth.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String loginId;
    private String passwordHash;
    private boolean temp;
    private Instant createdAt;

    public AdminAccount(String loginId, String passwordHash, Instant createdAt) {
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.temp = true;
        this.createdAt = createdAt;
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.temp = false;
    }
}
