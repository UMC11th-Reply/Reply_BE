package com.umc.reply.domain.generation.service;

import static com.umc.reply.domain.generation.service.GenerationInput.mask;

import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.domain.generation.port.ReplyModel.Input;
import com.umc.reply.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class GenerationContext {
    private static final int EXAMPLE_LIMIT = 400;
    private final JdbcClient jdbc;
    private final ToneService tones;
    private final Clock clock;
    private final JsonMapper mapper;

    private record Store(
            long id,
            String name,
            String category,
            String reward,
            boolean enabled,
            String contact,
            String updated,
            String noticesUpdated) {}

    private record Notice(String content, boolean always) {}

    record Context(
            Input input,
            List<String> always,
            String contact,
            List<String> related,
            List<String> banned,
            String settingsHash) {}

    @Transactional
    public Context load(long memberId, GenerationInput request) {
        var profile = tones.get(memberId);
        Tone tone = request.tone();
        if (request.polishing()) {
            // 별도 말투 칩 없이 정중하게 변환한다. 내 말투를 선택한 경우에만 예시를 참조한다.
            tone = profile.selectedTone() == Tone.PERSONAL ? Tone.PERSONAL : Tone.POLITE;
        }
        var store =
                jdbc.sql(
                                """
                                SELECT id,name,category,reward_policy,notice_enabled,contact,updated_at,notice_updated_at FROM store WHERE member_id=?
                                """)
                        .param(memberId)
                        .query((r, i) ->
                                new Store(
                                        r.getLong(1),
                                        r.getString(2),
                                        r.getString(3),
                                        r.getString(4),
                                        r.getBoolean(5),
                                        r.getString(6),
                                        r.getString(7),
                                        r.getString(8)))
                        .optional()
                        .orElse(new Store(0, null, null, null, false, null, null, null));
        List<String> examples = new ArrayList<>();
        if (tone == Tone.PERSONAL) {
            profile.samples().stream()
                    .map(sample -> mask(sample.content()))
                    .filter(s -> !s.isBlank())
                    .limit(5)
                    .forEach(examples::add);
            if (profile.useAcceptedReplies()) {
                jdbc
                        .sql(
                                "SELECT content FROM reply WHERE store_id=? ORDER BY created_at DESC,id DESC LIMIT 5")
                        .param(store.id())
                        .query(String.class)
                        .list()
                        .stream()
                        .map(GenerationInput::mask)
                        .filter(s -> !s.isBlank())
                        .map(GenerationContext::limitExample)
                        .forEach(examples::add);
            }
            if (examples.isEmpty()) {
                if (!request.polishing())
                    throw new BusinessException(ToneErrorCode.PERSONAL_UNAVAILABLE);
                tone = Tone.POLITE;
            }
        }
        List<String> banned =
                jdbc.sql("SELECT word FROM store_banned_word WHERE store_id=? ORDER BY id")
                        .param(store.id())
                        .query(String.class)
                        .list();
        List<String> menus =
                jdbc
                        .sql(
                                "SELECT name FROM store_menu WHERE store_id=? ORDER BY sort_order,id LIMIT 30")
                        .param(store.id())
                        .query(String.class)
                        .list()
                        .stream()
                        .map(GenerationInput::mask)
                        .toList();
        List<String> always = new ArrayList<>(), related = new ArrayList<>();
        if (store.enabled()) {
            jdbc.sql(
                            """
                            SELECT content,insertion FROM store_notice WHERE store_id=? AND (pinned OR ? BETWEEN start_date AND end_date)
                            ORDER BY pinned DESC,sort_order,id
                            """)
                    .params(store.id(), LocalDate.now(clock))
                    .query((r, i) ->
                            new Notice(r.getString(1), "EVERY_REPLY".equals(r.getString(2))))
                    .list()
                    .forEach(n -> {
                        if (n.always()) always.add(n.content());
                        else related.add(n.content());
                    });
        }
        // 변환할 때도 설정 변경은 감지하되 공지·메뉴를 모델에 전달하거나 결과에 붙이지 않는다.
        String settingsHash =
                GenerationInput.digest(
                        mapper.writeValueAsString(store),
                        mapper.writeValueAsString(profile),
                        request.polishing()
                                ? mapper.writeValueAsString(List.of(menus, always, related))
                                : null);
        return new Context(
                new Input(
                        mask(request.review()),
                        mask(request.text()),
                        request.rating(),
                        tone,
                        request.situation(),
                        request.causes(),
                        request.polishing() ? null : mask(store.name()),
                        request.polishing() ? null : store.category(),
                        request.polishing() ? null : mask(store.reward()),
                        request.polishing() ? List.of() : menus,
                        banned.stream()
                                .map(GenerationInput::mask)
                                .filter(s -> !s.isBlank())
                                .toList(),
                        examples,
                        request.polishing()
                                ? List.of()
                                : related.stream().map(GenerationInput::mask).toList()),
                request.polishing() ? List.of() : always,
                request.polishing() ? null : store.contact(),
                request.polishing() ? List.of() : related,
                banned,
                settingsHash);
    }

    // 식별자가 잘려서 남지 않도록 전체를 가린 다음 유니코드 문자 단위로 자른다.
    private static String limitExample(String content) {
        if (content.codePointCount(0, content.length()) <= EXAMPLE_LIMIT) return content;
        return content.substring(0, content.offsetByCodePoints(0, EXAMPLE_LIMIT));
    }
}
