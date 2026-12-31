package com.umc.reply.domain.reply.entity;

import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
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
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

/** 사장님이 답글창에 넣은 답글. 리뷰 없이 다듬은 답글은 리뷰, 별점, 상황이 null이다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reply {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long storeId;

    /** 생성 기록이 지워지면 null이 된다. */
    private Long generationId;

    private UUID requestKey;

    /** 개인정보를 지운 리뷰 */
    private String review;

    private String content;

    private Short rating;

    @Enumerated(EnumType.STRING)
    private ReviewSituation situation;

    /** 목록에서 답글마다 따로 조회하지 않고 한 번에 읽는다. */
    @BatchSize(size = 100)
    @ElementCollection
    @CollectionTable(name = "reply_cause", joinColumns = @JoinColumn(name = "reply_id"))
    @Column(name = "cause")
    @Enumerated(EnumType.STRING)
    private Set<ReviewCause> causes = new HashSet<>();

    private boolean urgent;

    private Instant createdAt;

    public void addCauses(Collection<ReviewCause> causes) {
        this.causes.addAll(causes);
    }
}
