package com.umc.reply.domain.generation.service;

import com.umc.reply.domain.generation.dto.response.GenerationResponses.*;
import com.umc.reply.domain.generation.exception.GenerationErrorCode;
import com.umc.reply.domain.generation.port.ReplyModel.*;
import com.umc.reply.domain.generation.service.GenerationContext.Context;
import com.umc.reply.global.exception.BusinessException;
import java.util.*;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class CandidatePolicy {
    private CandidatePolicy() {}

    private static final List<Strategy> STANDARD_ORDER =
            List.of(Strategy.APOLOGY_IMPROVE, Strategy.APOLOGY_EXPLAIN, Strategy.APOLOGY_CONTACT);
    private static final List<Strategy> URGENT_ORDER =
            List.of(Strategy.APOLOGY_CONTACT, Strategy.APOLOGY_IMPROVE, Strategy.APOLOGY_EXPLAIN);

    private static final Pattern PROMISE =
            Pattern.compile("무조건|반드시|100%|(?:보상|환불|재배송|무료).{0,10}(?:드리|드릴|하겠|해드|해 드)");
    private static final Pattern SAFETY = Pattern.compile("절대.{0,6}(안전|문제없)|완벽.{0,4}안전|안전.{0,4}보장");

    static List<Candidate> validate(Context ctx, Result result) {
        Input input = ctx.input();
        boolean polish = input.text() != null;
        require(
                "SITUATION",
                result != null
                        && result.situationUncertain() != null
                        && (result.situation() == null) == (input.review() == null));
        require(
                "CLASSIFICATION",
                validSet(result.causes(), 2)
                        && validSet(result.urgentReasons(), 4)
                        && validSet(result.noticeIndexes(), ctx.related().size()));
        require(
                "NO_REVIEW",
                input.review() != null
                        || (!result.situationUncertain()
                                && result.causes().isEmpty()
                                && result.urgentReasons().isEmpty()));
        require(
                "OVERRIDE",
                input.situation() == null
                        || (input.situation() == result.situation()
                                && input.causes().equals(result.causes())
                                && !result.situationUncertain()));
        boolean urgent = !result.urgentReasons().isEmpty();
        boolean one =
                polish
                        || result.situation() == Situation.PRAISE
                        || result.situation() == Situation.REQUEST;
        require(
                "COUNT",
                result.candidates() != null && result.candidates().size() == (one ? 1 : 3));
        List<String> notices = new ArrayList<>(ctx.always());
        for (int i : result.noticeIndexes()) {
            require("NOTICE_INDEX", i >= 0 && i < ctx.related().size());
            notices.add(ctx.related().get(i));
        }
        String suffix = String.join("\n", notices.stream().distinct().limit(2).toList());
        Set<String> bodies = new HashSet<>();
        List<Candidate> candidates = new ArrayList<>();
        for (Draft draft : ordered(result.candidates(), one, urgent)) {
            require(
                    "DRAFT",
                    draft != null
                            && draft.content() != null
                            && draft.content().codePointCount(0, draft.content().length())
                                    <= (polish ? 2000 : 1000)
                            && validSet(draft.warnings(), Risk.values().length));
            String body = GenerationInput.mask(draft.content());
            require("BODY", !body.isBlank() && bodies.add(body));
            EnumSet<Risk> risks = EnumSet.noneOf(Risk.class);
            risks.addAll(draft.warnings());
            if (!body.equals(draft.content().strip().replaceAll("(?U)\\s+", " ")))
                risks.add(Risk.PERSONAL_INFO);
            if ((one && urgent && !polish) || draft.strategy() == Strategy.APOLOGY_CONTACT) {
                if (ctx.contact() != null && !ctx.contact().isBlank())
                    body += "\n가게 연락처 " + ctx.contact();
                else if (!body.contains("문의") && !body.contains("연락")) body += " 가게로 문의해 주세요.";
            }
            if (!suffix.isBlank()) body += "\n" + suffix;
            if (PROMISE.matcher(body).find()) risks.add(Risk.OVERPROMISE);
            if (SAFETY.matcher(body).find()) risks.add(Risk.SAFETY_ASSERTION);
            String content = body;
            if (ctx.banned().stream().anyMatch(w -> !w.isBlank() && content.contains(w)))
                risks.add(Risk.BANNED_WORD);
            candidates.add(
                    new Candidate(
                            draft.strategy(),
                            content,
                            !suffix.isBlank(),
                            risks.stream().map(CandidatePolicy::warning).toList()));
        }
        return List.copyOf(candidates);
    }

    private static List<Draft> ordered(List<Draft> drafts, boolean one, boolean urgent) {
        if (one) {
            require("SINGLE", drafts.getFirst() != null && drafts.getFirst().strategy() == null);
            return drafts;
        }
        var byStrategy = new EnumMap<Strategy, Draft>(Strategy.class);
        for (var draft : drafts) {
            require(
                    "STRATEGY",
                    draft != null
                            && draft.strategy() != null
                            && byStrategy.putIfAbsent(draft.strategy(), draft) == null);
        }
        var order = urgent ? URGENT_ORDER : STANDARD_ORDER;
        require("MISSING_STRATEGY", byStrategy.keySet().containsAll(order));
        return order.stream().map(byStrategy::get).toList();
    }

    private static boolean validSet(List<?> values, int max) {
        return values != null
                && values.size() <= max
                && values.stream().noneMatch(Objects::isNull)
                && new HashSet<>(values).size() == values.size();
    }

    private static void require(String rule, boolean condition) {
        if (!condition) {
            log.warn("generation_failure stage=VALIDATION rule={}", rule);
            throw new BusinessException(GenerationErrorCode.FAILED);
        }
    }

    private static Warning warning(Risk type) {
        return new Warning(
                type,
                switch (type) {
                    case PERSONAL_INFO -> "개인정보가 포함됐는지 확인해 주세요.";
                    case OVERPROMISE -> "실제로 지킬 수 있는 약속인지 확인해 주세요.";
                    case SAFETY_ASSERTION -> "안전을 단정하는 표현을 확인해 주세요.";
                    case COMPETITOR -> "다른 업체를 언급한 부분을 확인해 주세요.";
                    case PROFANITY -> "공격적인 표현을 확인해 주세요.";
                    case BANNED_WORD -> "가게 금지어가 포함되어 있어요.";
                });
    }
}
