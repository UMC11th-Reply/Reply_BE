package com.umc.reply.domain.member.entity;

import jakarta.persistence.Column;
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
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 처음 값은 DB 기본값을 쓰고, 바꿀 때는 보낸 값만 바꾸는 쿼리를 쓴다.
    @Column(insertable = false, updatable = false)
    private boolean allAlert;

    @Column(insertable = false, updatable = false)
    private boolean creditAlert;

    @Column(insertable = false, updatable = false)
    private boolean serviceAlert;

    @Column(insertable = false, updatable = false)
    private boolean reportAlert;

    /** 저장소에 있는 프로필 사진의 키. 사진이 없으면 null */
    private String profileImageKey;

    /** 가입 시각 */
    private Instant createdAt;

    public Member(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public void changeProfileImage(String profileImageKey) {
        this.profileImageKey = profileImageKey;
    }
}
