package com.umc.reply.domain.member.controller;

import com.umc.reply.domain.member.controller.docs.TermsControllerDocs;
import com.umc.reply.domain.member.dto.request.TermsAgreementRequest;
import com.umc.reply.domain.member.dto.response.ActiveTermsResponse;
import com.umc.reply.domain.member.dto.response.TermsAgreementResponse;
import com.umc.reply.domain.member.service.command.TermsCommandService;
import com.umc.reply.domain.member.service.query.TermsQueryService;
import com.umc.reply.global.response.ApiResponse;
import com.umc.reply.global.security.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class TermsController implements TermsControllerDocs {

    private final TermsQueryService termsQueryService;
    private final TermsCommandService termsCommandService;

    @Override
    @GetMapping("/terms/active")
    public ApiResponse<ActiveTermsResponse> getActive() {
        return ApiResponse.ok(ActiveTermsResponse.from(termsQueryService.findActive()));
    }

    @Override
    @PostMapping("/members/me/terms-agreements")
    public ApiResponse<TermsAgreementResponse> agree(
            @LoginMemberId long memberId, @RequestBody TermsAgreementRequest request) {
        termsCommandService.agree(memberId, request.agreements());
        // 필수 약관에 모두 동의하지 않으면 저장하지 않으므로 성공하면 항상 true다.
        return ApiResponse.ok(new TermsAgreementResponse(true));
    }
}
