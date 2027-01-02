package com.umc.reply.domain.member.dto.response;

import com.umc.reply.domain.member.entity.Terms;
import com.umc.reply.domain.member.enums.TermsType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ActiveTermsResponse(List<Item> items) {

    public static ActiveTermsResponse from(List<Terms> terms) {
        return new ActiveTermsResponse(terms.stream().map(Item::from).toList());
    }

    public record Item(
            @Schema(description = "약관 번호. 동의할 때 보냄", example = "1") long id,
            @Schema(description = "약관 종류", example = "SERVICE") TermsType type,
            @Schema(description = "버전", example = "1.0") String version,
            @Schema(description = "필수 동의 여부", example = "true") boolean required,
            @Schema(description = "약관 전문 주소", example = "https://reply.example/terms/service")
                    String contentUrl) {

        private static Item from(Terms terms) {
            return new Item(
                    terms.getId(),
                    terms.getType(),
                    terms.getVersion(),
                    terms.isRequired(),
                    terms.getContentUrl());
        }
    }
}
