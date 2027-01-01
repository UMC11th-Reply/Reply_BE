package com.umc.reply.domain.reply.dto.request;

import com.umc.reply.domain.reply.enums.ReviewCause;
import com.umc.reply.domain.reply.enums.ReviewSituation;
import com.umc.reply.domain.reply.validation.MatchesReview;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;
import org.hibernate.validator.constraints.UniqueElements;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

@MatchesReview
public record ReplySaveRequest(
        @Schema(description = "답글을 만든 내 생성 기록 번호", example = "101")
                @NotNull(message = "생성 기록 번호를 보내 주세요.")
                Long generationId,
        @Schema(
                        description = "개인정보를 가린 리뷰. 리뷰 없이 다듬었으면 null",
                        example = "포장이 아쉬웠어요.",
                        maxLength = 1000,
                        nullable = true)
                @Pattern(regexp = HAS_TEXT, message = "리뷰가 없으면 null로 보내 주세요.")
                @Pattern(regexp = STORABLE, message = "쓸 수 없는 문자가 있습니다.")
                @CodePointLength(max = 1000, message = "1,000자까지 보낼 수 있습니다.")
                String review,
        @Schema(description = "답글창에 넣은 답글", example = "불편을 드려 죄송합니다. 포장을 한 번 더 확인하겠습니다.")
                @NotNull(message = "저장할 답글이 없습니다.")
                @Pattern(regexp = HAS_TEXT, message = "저장할 답글이 없습니다.")
                @Pattern(regexp = STORABLE, message = "쓸 수 없는 문자가 있습니다.")
                String content,
        @Schema(description = "별점. 고르지 않았거나 리뷰가 없으면 null", example = "3", nullable = true)
                @Min(value = 1, message = "별점은 1부터 5까지입니다.")
                @Max(value = 5, message = "별점은 1부터 5까지입니다.")
                @JsonDeserialize(using = RatingDeserializer.class)
                Short rating,
        @Schema(description = "상황. 리뷰가 있으면 필수, 없으면 null", example = "COMPLAINT", nullable = true)
                ReviewSituation situation,
        @Schema(description = "원인. 2개까지, 없으면 빈 배열", example = "[\"PACKAGING\"]")
                @NotNull(message = "원인이 없으면 빈 배열로 보내 주세요.")
                @Size(max = 2, message = "원인은 2개까지 보낼 수 있습니다.")
                @UniqueElements(message = "같은 원인을 두 번 보낼 수 없습니다.")
                List<@NotNull(message = "원인을 확인해 주세요.") ReviewCause> causes,
        @Schema(description = "긴급 리뷰 여부. 리뷰가 없으면 false", example = "false")
                @NotNull(message = "긴급 여부를 보내 주세요.")
                Boolean urgent) {

    /** 전각 공백처럼 눈에 보이지 않는 글자만 있어도 빈 글로 본다. */
    private static final String HAS_TEXT = "(?sU).*\\S.*";

    /** 널 문자와 반만 남은 이모지(짝이 없는 서러게이트)는 PostgreSQL에 그대로 저장할 수 없다. */
    private static final String STORABLE = "[^\\x00\\p{Cs}]*";

    /** 리뷰와 답글이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "ReplySaveRequest[generationId=" + generationId + "]";
    }

    /** 3.5를 3으로 바꾸지 않고 400으로 답한다. */
    static class RatingDeserializer extends ValueDeserializer<Short> {

        @Override
        public Short deserialize(JsonParser parser, DeserializationContext context) {
            return parser.hasToken(JsonToken.VALUE_NUMBER_INT)
                    ? parser.getShortValue()
                    : (Short) context.handleUnexpectedToken(Short.class, parser);
        }
    }
}
