package com.umc.reply.domain.member.controller;

import com.umc.reply.domain.member.controller.docs.MemberControllerDocs;
import com.umc.reply.domain.member.dto.request.NotificationSettingsRequest;
import com.umc.reply.domain.member.dto.request.ProfileImageRequest;
import com.umc.reply.domain.member.dto.request.ProfileImageUploadRequest;
import com.umc.reply.domain.member.dto.response.MyInfoResponse;
import com.umc.reply.domain.member.dto.response.NotificationSettingsResponse;
import com.umc.reply.domain.member.dto.response.ProfileImageUploadResponse;
import com.umc.reply.domain.member.service.command.MemberCommandService;
import com.umc.reply.domain.member.service.command.ProfileImageCommandService;
import com.umc.reply.domain.member.service.command.WithdrawService;
import com.umc.reply.domain.member.service.query.MemberQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/members/me")
public class MemberController implements MemberControllerDocs {

    private final MemberQueryService memberQueryService;
    private final MemberCommandService memberCommandService;
    private final WithdrawService withdrawService;
    private final ProfileImageCommandService profileImageCommandService;

    @Override
    @GetMapping
    public ApiResponse<MyInfoResponse> getMyInfo(@LoginMemberId long memberId) {
        return ApiResponse.ok(memberQueryService.getMyInfo(memberId));
    }

    @Override
    @GetMapping("/settings")
    public ApiResponse<NotificationSettingsResponse> getSettings(@LoginMemberId long memberId) {
        return ApiResponse.ok(memberQueryService.getSettings(memberId));
    }

    @Override
    @PatchMapping("/settings")
    public ApiResponse<NotificationSettingsResponse> changeSettings(
            @LoginMemberId long memberId, @RequestBody NotificationSettingsRequest request) {
        memberCommandService.changeSettings(memberId, request);
        return ApiResponse.ok(memberQueryService.getSettings(memberId));
    }

    @Override
    @PostMapping("/profile-image/upload-url")
    public ApiResponse<ProfileImageUploadResponse> issueProfileImageUploadUrl(
            @LoginMemberId long memberId, @RequestBody ProfileImageUploadRequest request) {
        return ApiResponse.ok(profileImageCommandService.issueUploadUrl(memberId, request));
    }

    @Override
    @PutMapping("/profile-image")
    public ApiResponse<Void> changeProfileImage(
            @LoginMemberId long memberId, @RequestBody ProfileImageRequest request) {
        profileImageCommandService.change(memberId, request.imageKey());
        return ApiResponse.ok(null);
    }

    @Override
    @DeleteMapping("/profile-image")
    public ApiResponse<Void> removeProfileImage(@LoginMemberId long memberId) {
        profileImageCommandService.remove(memberId);
        return ApiResponse.ok(null);
    }

    @Override
    @DeleteMapping
    public ApiResponse<Void> withdraw(@LoginMemberId long memberId) {
        withdrawService.withdraw(memberId);
        return ApiResponse.ok(null);
    }
}
