package com.umc.reply.domain.member.controller.docs;

import com.umc.reply.domain.member.dto.request.NotificationSettingsRequest;
import com.umc.reply.domain.member.dto.request.ProfileImageRequest;
import com.umc.reply.domain.member.dto.request.ProfileImageUploadRequest;
import com.umc.reply.domain.member.dto.response.MyInfoResponse;
import com.umc.reply.domain.member.dto.response.NotificationSettingsResponse;
import com.umc.reply.domain.member.dto.response.ProfileImageUploadResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "회원")
public interface MemberControllerDocs {

    @Operation(summary = "[G103] 내 계정", description = "로그인한 회원의 정보를 줍니다.")
    ApiResponse<MyInfoResponse> getMyInfo(long memberId);

    @Operation(summary = "[G103] 알림 설정 보기", description = "회원의 알림 설정을 줍니다.")
    ApiResponse<NotificationSettingsResponse> getSettings(long memberId);

    @Operation(
            summary = "[G103] 알림 설정 바꾸기",
            description =
                    """
                    바꿀 값만 보냅니다. null은 보낼 수 없습니다.
                    전체 알림을 끄면 푸시만 보내지 않고, 나머지 설정과 앱의 알림 목록은 그대로입니다.
                    """)
    ApiResponse<NotificationSettingsResponse> changeSettings(
            long memberId, NotificationSettingsRequest request);

    @Operation(
            summary = "[G101] 프로필 사진 업로드 주소 받기",
            description =
                    """
                    10분 동안 쓸 수 있는 주소를 줍니다. 보낸 형식을 Content-Type으로 넣고 같은 크기의 사진을 PUT으로 올린 뒤,
                    `imageKey`를 프로필 사진 저장에 보냅니다.
                    """)
    ApiResponse<ProfileImageUploadResponse> issueProfileImageUploadUrl(
            long memberId, @Valid ProfileImageUploadRequest request);

    @Operation(
            summary = "[G101] 프로필 사진 저장",
            description = "올린 사진을 프로필로 저장합니다. 이전 사진은 지웁니다. 사진 주소는 내 계정에서 줍니다.")
    ApiResponse<Void> changeProfileImage(long memberId, @Valid ProfileImageRequest request);

    @Operation(summary = "[G101] 프로필 사진 삭제", description = "사진이 없어도 성공합니다.")
    ApiResponse<Void> removeProfileImage(long memberId);

    @Operation(
            summary = "[G103] 회원 탈퇴",
            description =
                    """
                    회원의 데이터와 사진을 모두 지우며 되돌릴 수 없습니다.
                    같은 달에 다시 가입하면 이번 달에 쓴 횟수와 광고로 받은 횟수를 이어받습니다.
                    개발 서버에서 여러 명이 함께 쓰는 1번 회원으로는 부르지 마세요.
                    """)
    ApiResponse<Void> withdraw(long memberId);
}
