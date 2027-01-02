package com.umc.reply.domain.admin.feedback.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;

/** 문의 목록 정렬. 순서가 같으면 최신 문의부터 보여준다. */
@Getter
@RequiredArgsConstructor
public enum FeedbackSort {
    LATEST(Sort.by("createdAt", "id").descending()),
    OLDEST(Sort.by("createdAt", "id")),
    /** 상태 이름의 역순이 접수(RECEIVED), 반영 완료(APPLIED), 답변 완료(ANSWERED) 순서다. */
    UNANSWERED(Sort.by("status", "createdAt", "id").descending()),
    TYPE(Sort.by("type").and(Sort.by("createdAt", "id").descending()));

    private final Sort sort;
}
