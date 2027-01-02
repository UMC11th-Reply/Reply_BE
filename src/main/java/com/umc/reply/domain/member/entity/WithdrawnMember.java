package com.umc.reply.domain.member.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 탈퇴한 달에 다시 가입하면 이어받을 횟수. 누구인지는 해시로만 남긴다. */
@Entity
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WithdrawnMember {

    /** 소셜 계정을 서버 비밀키로 해시한 값 */
    @Id private String identityHash;

    private int usedCount;

    private int adCount;

    private Instant withdrawnAt;
}
