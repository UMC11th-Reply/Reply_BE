package com.umc.reply.domain.store.entity;

import com.umc.reply.domain.store.enums.ReviewApp;
import com.umc.reply.domain.store.enums.StoreCategory;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLOrder;

/** 회원 한 명의 가게. 가입할 때 빈 가게로 만들어진다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Store {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long memberId;

    private String name;

    @Enumerated(EnumType.STRING)
    private StoreCategory category;

    private String contact;

    private String rewardPolicy;

    private boolean noticeEnabled;

    /** 공지를 추가, 수정, 삭제하거나 순서를 바꾼 시각. 등록한 적이 없으면 null이다. */
    private Instant noticeUpdatedAt;

    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "store_review_app", joinColumns = @JoinColumn(name = "store_id"))
    @Column(name = "app")
    @Enumerated(EnumType.STRING)
    private Set<ReviewApp> reviewApps = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "store_menu", joinColumns = @JoinColumn(name = "store_id"))
    @Column(name = "name")
    @OrderColumn(name = "sort_order")
    private List<String> menus = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "store_banned_word", joinColumns = @JoinColumn(name = "store_id"))
    @Column(name = "word")
    @SQLOrder("id")
    private List<String> bannedWords = new ArrayList<>();

    public void changeProfile(
            String name, StoreCategory category, Collection<ReviewApp> reviewApps) {
        this.name = name;
        this.category = category;
        this.reviewApps = new HashSet<>(reviewApps);
    }

    // 기존 목록을 고치면 순서만 바꿔도 UNIQUE에 걸린다. 새 목록을 넣어 모두 지운 뒤 다시 저장하게 한다.
    public void changeMenus(List<String> menus) {
        this.menus = new ArrayList<>(menus);
    }

    public void changeBannedWords(List<String> bannedWords) {
        this.bannedWords = new ArrayList<>(bannedWords);
    }

    /** 빈 문자열이면 지운다. */
    public void changeContact(String contact) {
        this.contact = contact.isEmpty() ? null : contact;
    }

    /** 빈 문자열이면 지운다. */
    public void changeRewardPolicy(String rewardPolicy) {
        this.rewardPolicy = rewardPolicy.isEmpty() ? null : rewardPolicy;
    }

    public void changeNoticeEnabled(boolean noticeEnabled) {
        this.noticeEnabled = noticeEnabled;
    }

    public void markUpdated(Instant now) {
        this.updatedAt = now;
    }

    public void markNoticeUpdated(Instant now) {
        this.noticeUpdatedAt = now;
    }
}
