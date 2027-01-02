package com.umc.reply.domain.member.service.command;

import com.umc.reply.domain.feedback.enums.FeedbackImageType;
import com.umc.reply.domain.member.dto.request.ProfileImageUploadRequest;
import com.umc.reply.domain.member.dto.response.ProfileImageUploadResponse;
import com.umc.reply.domain.member.exception.MemberErrorCode;
import com.umc.reply.domain.member.service.query.MemberQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.external.storage.StorageClient;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;

/** 프로필 사진. 형식과 크기 기준은 문의 사진과 같다. 저장소를 부르므로 트랜잭션을 열지 않는다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileImageCommandService {

    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Duration UPLOAD_VALIDITY = Duration.ofMinutes(10);

    private final MemberCommandService memberCommandService;
    private final MemberQueryService memberQueryService;
    private final StorageClient storageClient;
    private final Clock clock;

    /** 사진 한 장을 올릴 주소를 만든다. 부를 때마다 새 키를 만든다. */
    public ProfileImageUploadResponse issueUploadUrl(
            long memberId, ProfileImageUploadRequest request) {
        memberQueryService.validateExists(memberId);
        FeedbackImageType type =
                FeedbackImageType.find(request.contentType())
                        .filter(found -> request.sizeBytes() <= MAX_SIZE_BYTES)
                        .orElseThrow(ProfileImageCommandService::invalidImage);
        String imageKey = keyPrefix(memberId) + UUID.randomUUID() + "." + type.getExtension();
        return ProfileImageUploadResponse.of(
                imageKey,
                storageClient.presignUpload(
                        imageKey, type.getContentType(), request.sizeBytes(), UPLOAD_VALIDITY),
                clock.getZone());
    }

    /** 본인이 올린 사진만 프로필로 저장하고, 이전 사진은 지운다. */
    public void change(long memberId, String imageKey) {
        if (!imageKey.matches(keyPrefix(memberId) + "[0-9a-f-]{36}\\.(jpg|png|heic)")
                || !storageClient.exists(imageKey)) {
            throw invalidImage();
        }
        deleteFile(memberCommandService.changeProfileImage(memberId, imageKey), imageKey);
    }

    /** 사진이 없어도 성공한다. */
    public void remove(long memberId) {
        deleteFile(memberCommandService.changeProfileImage(memberId, null), null);
    }

    /** 프로필은 이미 바뀌었으므로 이전 파일을 지우지 못해도 요청은 성공한다. */
    private void deleteFile(String oldKey, String newKey) {
        if (oldKey == null || oldKey.equals(newKey)) {
            return;
        }
        try {
            storageClient.delete(oldKey);
        } catch (SdkException e) {
            log.warn("이전 프로필 사진을 지우지 못함: key={}", oldKey);
        }
    }

    private static String keyPrefix(long memberId) {
        return "profile/" + memberId + "/";
    }

    private static BusinessException invalidImage() {
        return new BusinessException(MemberErrorCode.PROFILE_IMAGE_INVALID);
    }
}
