package com.umc.reply.domain.store.dto.request;

import com.umc.reply.domain.store.enums.ReviewApp;
import com.umc.reply.domain.store.enums.StoreCategory;
import com.umc.reply.global.validation.NoNullCharacter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;
import org.hibernate.validator.constraints.UniqueElements;

/** 안 보낸 값과 null은 그대로 둔다. 글자 수는 앞뒤 공백을 빼고 센다. */
public record StoreUpdateRequest(
        @Schema(description = "가게 이름. category가 비어 있으면 같이 보냄", example = "리플리 카페", maxLength = 20)
                @Size(min = 1, message = "비워 둘 수 없습니다.")
                @CodePointLength(max = 20, message = "20자까지 쓸 수 있습니다.")
                @NoNullCharacter
                String name,
        @Schema(description = "업종. 바꾸면 reviewApps도 같이 보냄", example = "CAFE") StoreCategory category,
        @Schema(description = "리뷰 받는 앱. 업종에 맞는 앱만", example = "[\"BAEMIN\"]")
                @UniqueElements(message = "같은 앱을 두 번 고를 수 없습니다.")
                List<@NotNull(message = "앱을 골라 주세요.") ReviewApp> reviewApps,
        @Schema(description = "메뉴 전체. 50개까지", example = "[\"아메리카노\"]")
                List<
                                @NotBlank(message = "비워 둘 수 없습니다.")
                                @CodePointLength(max = 20, message = "20자까지 쓸 수 있습니다.")
                                @NoNullCharacter String>
                        menus,
        @Schema(description = "연락처. 빈 문자열이면 지움", example = "000-0000-0000")
                @Pattern(regexp = "[0-9-]{0,14}", message = "숫자와 하이픈만 14자까지 쓸 수 있습니다.")
                String contact,
        @Schema(description = "보상 정책. 빈 문자열이면 지움", example = "다음 주문 때 챙겨 드려요", maxLength = 50)
                @CodePointLength(max = 50, message = "50자까지 쓸 수 있습니다.")
                @NoNullCharacter
                String rewardPolicy,
        @Schema(description = "금지어 전체. 50개까지", example = "[\"무조건\"]")
                List<
                                @NotBlank(message = "비워 둘 수 없습니다.")
                                @CodePointLength(max = 15, message = "15자까지 쓸 수 있습니다.")
                                @NoNullCharacter String>
                        bannedWords,
        @Schema(description = "답글에 공지 넣기") Boolean noticeEnabled) {

    public StoreUpdateRequest {
        name = strip(name);
        menus = stripAll(menus);
        contact = strip(contact);
        rewardPolicy = strip(rewardPolicy);
        bannedWords = stripAll(bannedWords);
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    private static List<String> stripAll(List<String> values) {
        return values == null ? null : values.stream().map(StoreUpdateRequest::strip).toList();
    }
}
