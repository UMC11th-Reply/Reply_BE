package com.umc.reply.domain.store.entity;

import com.umc.reply.domain.store.enums.NoticeInsertion;
import com.umc.reply.domain.store.enums.NoticeStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 가게 공지. 고정한 공지는 시작하는 날과 끝나는 날이 없다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreNotice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long storeId;

    private String content;

    @Enumerated(EnumType.STRING)
    private NoticeInsertion insertion;

    private boolean pinned;

    private LocalDate startDate;

    private LocalDate endDate;

    private int sortOrder;

    public StoreNotice(long storeId, int sortOrder) {
        this.storeId = storeId;
        this.sortOrder = sortOrder;
    }

    public void change(
            String content,
            NoticeInsertion insertion,
            boolean pinned,
            LocalDate startDate,
            LocalDate endDate) {
        this.content = content;
        this.insertion = insertion;
        this.pinned = pinned;
        this.startDate = pinned ? null : startDate;
        this.endDate = pinned ? null : endDate;
    }

    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public NoticeStatus statusOn(LocalDate today) {
        if (pinned) {
            return NoticeStatus.ONGOING;
        }
        if (endDate.isBefore(today)) {
            return NoticeStatus.ENDED;
        }
        return startDate.isAfter(today) ? NoticeStatus.SCHEDULED : NoticeStatus.ONGOING;
    }

    public boolean isEndedOn(LocalDate today) {
        return statusOn(today) == NoticeStatus.ENDED;
    }
}
