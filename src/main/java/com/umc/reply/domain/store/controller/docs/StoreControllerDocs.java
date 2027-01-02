package com.umc.reply.domain.store.controller.docs;

import com.umc.reply.domain.store.dto.request.StoreUpdateRequest;
import com.umc.reply.domain.store.dto.response.StoreResponse;
import com.umc.reply.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "가게")
public interface StoreControllerDocs {

    @Operation(
            summary = "[B101, B102] 가게 정보 보기",
            description = "온보딩에서 가게 정보를 건너뛴 회원은 name과 category가 null입니다.")
    ApiResponse<StoreResponse> getMyStore(long memberId);

    @Operation(
            summary = "[A105, B101, B102, D107] 가게 정보 저장",
            description =
                    """
                    바꾼 값만 보냅니다. 안 보낸 값과 null은 그대로 둡니다.
                    - 목록은 보낸 것으로 통째로 바뀌고, 빈 배열이면 모두 지웁니다.
                    - contact와 rewardPolicy는 빈 문자열을 보내면 지웁니다.
                    - 409: STORE_MENU_DUPLICATED, STORE_MENU_LIMIT_EXCEEDED, \
                    STORE_BANNED_WORD_DUPLICATED, STORE_BANNED_WORD_LIMIT_EXCEEDED
                    """)
    ApiResponse<StoreResponse> updateMyStore(long memberId, StoreUpdateRequest request);
}
