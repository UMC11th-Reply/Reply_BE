package com.umc.reply.domain.feedback.service.command;

import com.umc.reply.domain.feedback.dto.request.FeedbackCreateRequest;
import com.umc.reply.domain.feedback.dto.response.FeedbackCreateResponse;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import com.umc.reply.global.exception.InvalidInputException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 저장소에서 사진을 확인하므로 트랜잭션을 열지 않고, 저장할 때만 연다. */
@Service
@RequiredArgsConstructor
public class FeedbackCommandService {

    private final FeedbackImageCommandService feedbackImageCommandService;
    private final FeedbackSaveService feedbackSaveService;

    /** 같은 키로 같은 내용을 다시 보내면 처음 접수한 결과를 돌려준다. */
    public FeedbackCreateResponse create(
            long memberId, UUID requestKey, FeedbackCreateRequest request) {
        validate(request);
        feedbackImageCommandService.validateKeys(memberId, request.type(), request.imageKeys());
        return feedbackSaveService
                .findSaved(memberId, requestKey, request)
                .orElseGet(() -> {
                    feedbackImageCommandService.validateUploaded(request.imageKeys());
                    return feedbackSaveService.save(memberId, requestKey, request);
                });
    }

    private void validate(FeedbackCreateRequest request) {
        boolean awkward = request.type() == FeedbackType.AWKWARD;
        if (!awkward && request.title() == null) {
            throw new InvalidInputException("title", "제목을 입력해 주세요.");
        }
        if (!awkward && request.content() == null) {
            throw new InvalidInputException("content", "내용을 입력해 주세요.");
        }
        requireOnlyFor(awkward, "reason", request.reason(), "어색한 이유를 골라 주세요.");
        requireOnlyFor(
                request.type() == FeedbackType.BUG,
                "reproduction",
                request.reproduction(),
                "다시 생기는지 골라 주세요.");
    }

    private void requireOnlyFor(boolean required, String field, Object value, String message) {
        if (required && value == null) {
            throw new InvalidInputException(field, message);
        }
        if (!required && value != null) {
            throw new InvalidInputException(field, "이 문의 유형에는 보낼 수 없습니다.");
        }
    }
}
