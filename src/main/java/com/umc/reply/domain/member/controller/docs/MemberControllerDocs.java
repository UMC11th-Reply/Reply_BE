package com.umc.reply.domain.member.controller.docs;

import com.umc.reply.domain.member.dto.response.MyInfoResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "회원")
public interface MemberControllerDocs {

    @Operation(summary = "[G103] 내 계정", description = "로그인한 회원의 정보를 줍니다.")
    ApiResponse<MyInfoResponse> getMyInfo(long memberId);
}
