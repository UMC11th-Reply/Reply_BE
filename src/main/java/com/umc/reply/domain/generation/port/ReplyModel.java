package com.umc.reply.domain.generation.port;

import com.umc.reply.domain.generation.enums.Tone;
import java.util.List;

public interface ReplyModel {
    enum Situation {
        PRAISE,
        COMPLAINT,
        SEVERE,
        REQUEST,
        MALICIOUS
    }

    enum Cause {
        TASTE,
        QUANTITY,
        PACKAGING,
        DELIVERY,
        DELAY,
        MISSING,
        HYGIENE,
        PRICE,
        SERVICE
    }

    enum Urgency {
        HYGIENE,
        REFUND,
        HEALTH,
        ABUSE
    }

    enum Strategy {
        APOLOGY_IMPROVE,
        APOLOGY_EXPLAIN,
        APOLOGY_CONTACT
    }

    enum Risk {
        PERSONAL_INFO,
        OVERPROMISE,
        SAFETY_ASSERTION,
        COMPETITOR,
        PROFANITY,
        BANNED_WORD
    }

    record Input(
            String review,
            String text,
            Integer rating,
            Tone tone,
            Situation situation,
            List<Cause> causes,
            String storeName,
            String category,
            String rewardPolicy,
            List<String> menus,
            List<String> bannedWords,
            List<String> examples,
            List<String> relatedNotices) {}

    record Draft(Strategy strategy, String content, List<Risk> warnings) {}

    record Result(
            Situation situation,
            Boolean situationUncertain,
            List<Cause> causes,
            List<Urgency> urgentReasons,
            List<Draft> candidates,
            List<Integer> noticeIndexes) {}

    void ensureConfigured();

    Result generate(Input input);
}
