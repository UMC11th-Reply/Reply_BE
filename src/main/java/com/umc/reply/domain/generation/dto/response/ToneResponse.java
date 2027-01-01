package com.umc.reply.domain.generation.dto.response;

import com.umc.reply.domain.generation.enums.Tone;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ToneResponse(
        Tone selectedTone,
        boolean useAcceptedReplies,
        @Schema(description = "직접 등록한 예시 또는 반영 가능한 채택 답글이 있는지 여부") boolean personalAvailable,
        @Schema(description = "직접 추가한 예시만 최신순으로 반환") List<ToneSampleResponse> samples) {}
