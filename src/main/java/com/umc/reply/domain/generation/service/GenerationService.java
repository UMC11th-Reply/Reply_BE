package com.umc.reply.domain.generation.service;

import com.umc.reply.domain.generation.dto.request.GenerationRequests.*;
import com.umc.reply.domain.generation.dto.response.GenerationResponses.*;
import com.umc.reply.domain.generation.exception.GenerationErrorCode;
import com.umc.reply.domain.generation.port.ReplyModel;
import com.umc.reply.global.exception.BusinessException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GenerationService {
    private final GenerationLedger ledger;
    private final GenerationContext context;
    private final ReplyModel model;

    public Generated create(long memberId, UUID key, Create request) {
        return run(
                memberId,
                new GenerationInput(
                        key,
                        null,
                        request.review(),
                        null,
                        request.rating(),
                        request.tone(),
                        null,
                        null));
    }

    public Generated regenerate(long memberId, long id, Regenerate request) {
        return run(
                memberId,
                new GenerationInput(
                        null,
                        id,
                        request.review(),
                        null,
                        request.rating(),
                        request.tone(),
                        request.situation(),
                        request.causes()));
    }

    public Polished polish(long memberId, UUID key, Polish request) {
        var result =
                run(
                        memberId,
                        new GenerationInput(
                                key,
                                request.generationId(),
                                request.review(),
                                request.text(),
                                null,
                                null,
                                null,
                                null));
        var candidate = result.candidates().getFirst();
        return new Polished(
                result.generationId(),
                candidate.content(),
                candidate.warnings(),
                result.remainingCount(),
                result.situation(),
                result.causes(),
                result.urgent());
    }

    // 모델을 기다리는 동안 DB 연결이나 행 잠금을 유지하지 않는다.
    private Generated run(long memberId, GenerationInput input) {
        long started = System.nanoTime();
        var ctx = context.load(memberId, input);
        model.ensureConfigured();
        var request = ledger.begin(memberId, input, ctx);
        var attempt = request.attempt();
        try {
            GenerationLedger.checkDeadline(started);
            var reply = request.cached();
            if (reply == null) {
                var output = model.generate(ctx.input());
                var candidates = CandidatePolicy.validate(ctx, output);
                reply =
                        new GenerationCache.Reply(
                                output.situation(),
                                output.situationUncertain(),
                                output.causes(),
                                output.urgentReasons(),
                                candidates);
            }
            return reply.response(attempt.id(), ledger.succeed(request, reply, started));
        } catch (RuntimeException e) {
            var error =
                    e instanceof BusinessException business
                            ? business
                            : new BusinessException(GenerationErrorCode.FAILED);
            ledger.fail(attempt, error.getErrorCode().getCode());
            throw error;
        }
    }
}
