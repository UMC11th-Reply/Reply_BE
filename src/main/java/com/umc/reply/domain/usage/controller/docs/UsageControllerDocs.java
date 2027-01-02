package com.umc.reply.domain.usage.controller.docs;

import com.umc.reply.domain.usage.dto.response.UsageResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "사용량")
public interface UsageControllerDocs {

    @Operation(
            summary = "[D101, G101] 이번 달 사용량",
            description =
                    "한국 시간으로 매월 1일 0시에 새로 시작합니다. " + "같은 달에 다시 가입해 이어받은 횟수는 dailyCounts에 없습니다.")
    ApiResponse<UsageResponse> getMyUsage(long memberId);
}
