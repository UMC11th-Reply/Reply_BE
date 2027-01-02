package com.umc.reply.domain.generation.dto.response;

import com.umc.reply.domain.generation.port.ReplyModel.*;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public final class GenerationResponses {
    private GenerationResponses() {}

    public record Warning(Risk type, String message) {}

    public record Candidate(
            @Schema(description = "개선 약속, 상황 설명, 연락 안내 중 하나. 단일 카드는 null입니다.", nullable = true)
                    Strategy strategy,
            String content,
            boolean noticeIncluded,
            List<Warning> warnings) {}

    public record Generated(
            long generationId,
            Situation situation,
            boolean situationUncertain,
            List<Cause> causes,
            boolean urgent,
            List<Urgency> urgentReasons,
            @Schema(
                            description =
                                    "칭찬·요구 1장, 불만·악성 3장. 개선 약속 → 상황 설명 → 연락 안내 순서로 표시하며 긴급 시 연락 안내가 맨 앞입니다.")
                    List<Candidate> candidates,
            int remainingCount) {}

    public record Polished(
            long generationId,
            @Schema(description = "공백 포함 50자 이하는 툴바 한 줄, 51자 이상은 큰 카드로 표시할 전체 답글입니다.")
                    String content,
            List<Warning> warnings,
            int remainingCount,
            @Schema(
                            description = "고객 리뷰를 참고하지 않았으면 null, causes는 빈 배열, urgent는 false입니다.",
                            nullable = true)
                    Situation situation,
            List<Cause> causes,
            boolean urgent) {}
}
