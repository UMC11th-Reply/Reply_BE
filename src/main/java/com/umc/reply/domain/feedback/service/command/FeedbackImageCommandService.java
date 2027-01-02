package com.umc.reply.domain.feedback.service.command;

import com.umc.reply.domain.feedback.dto.request.FeedbackImageUploadRequest;
import com.umc.reply.domain.feedback.dto.response.FeedbackImageUploadResponse;
import com.umc.reply.domain.feedback.enums.FeedbackImageType;
import com.umc.reply.domain.feedback.enums.FeedbackType;
import com.umc.reply.domain.feedback.exception.FeedbackErrorCode;
import com.umc.reply.domain.member.service.query.MemberQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Clock;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 문의 사진. 저장소를 부르므로 트랜잭션을 열지 않는다. */
@Service
@RequiredArgsConstructor
public class FeedbackImageCommandService {

    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    private static final int MAX_COUNT = 3;
    private static final Duration UPLOAD_VALIDITY = Duration.ofMinutes(10);

    private final MemberQueryService memberQueryService;
    private final StorageClient storageClient;
    private final Clock clock;

    /** 사진 한 장을 올릴 주소를 만든다. 부를 때마다 새 키를 만든다. */
    public FeedbackImageUploadResponse issueUploadUrl(
            long memberId, FeedbackImageUploadRequest request) {
        memberQueryService.validateExists(memberId);
        FeedbackImageType type =
                FeedbackImageType.find(request.contentType())
                        .filter(found -> request.sizeBytes() <= MAX_SIZE_BYTES)
                        .orElseThrow(FeedbackImageCommandService::invalidImage);
        String imageKey = keyPrefix(memberId) + UUID.randomUUID() + "." + type.getExtension();
        return FeedbackImageUploadResponse.of(
                imageKey,
                storageClient.presignUpload(
                        imageKey, type.getContentType(), request.sizeBytes(), UPLOAD_VALIDITY),
                clock.getZone());
    }

    /** 버그 신고에 본인이 올린 사진만 3장까지 받는다. */
    void validateKeys(long memberId, FeedbackType type, List<String> imageKeys) {
        if (imageKeys.isEmpty()) {
            return;
        }
        if (type != FeedbackType.BUG
                || imageKeys.size() > MAX_COUNT
                || new HashSet<>(imageKeys).size() != imageKeys.size()
                || !imageKeys.stream().allMatch(key -> isOwnKey(memberId, key))) {
            throw invalidImage();
        }
    }

    void validateUploaded(List<String> imageKeys) {
        if (!imageKeys.stream().allMatch(storageClient::exists)) {
            throw invalidImage();
        }
    }

    private static boolean isOwnKey(long memberId, String key) {
        return key.matches(keyPrefix(memberId) + "[0-9a-f-]{36}\\.(jpg|png|heic)");
    }

    private static String keyPrefix(long memberId) {
        return "feedback/" + memberId + "/";
    }

    private static BusinessException invalidImage() {
        return new BusinessException(FeedbackErrorCode.IMAGE_INVALID);
    }
}
