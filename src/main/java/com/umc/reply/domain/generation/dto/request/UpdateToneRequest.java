package com.umc.reply.domain.generation.dto.request;

import com.umc.reply.domain.generation.enums.Tone;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "변경할 항목을 하나 이상 전달합니다. 생략한 항목은 유지합니다.")
public record UpdateToneRequest(Tone selectedTone, Boolean useAcceptedReplies) {}
