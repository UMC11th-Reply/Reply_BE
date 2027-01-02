package com.umc.reply;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.umc.reply.domain.generation.dto.request.GenerationRequests.*;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.GenerationErrorCode;
import com.umc.reply.domain.generation.port.ReplyModel;
import com.umc.reply.domain.generation.port.ReplyModel.*;
import com.umc.reply.domain.generation.service.GenerationService;
import com.umc.reply.domain.usage.service.query.UsageQueryService;
import com.umc.reply.global.exception.BusinessException;
import java.text.Normalizer;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
class GenerationApiTest {
    @Autowired com.umc.reply.domain.generation.service.GenerationLedger ledger;

    @Test
    void recoveryRejectsLateSuccessAndAllowsSafeRetry() {
        when(model.generate(any()))
                .thenAnswer(call -> {
                    assertThatThrownBy(() -> service.create(member, key, create))
                            .isInstanceOfSatisfying(
                                    BusinessException.class,
                                    e ->
                                            assertThat(e.getErrorCode())
                                                    .isEqualTo(GenerationErrorCode.IN_PROGRESS));
                    jdbc.sql(
                                    "UPDATE generation SET updated_at=now()-interval '2 minutes' WHERE member_id=?")
                            .param(member)
                            .update();
                    ledger.recover();
                    return praise;
                })
                .thenReturn(praise);
        assertThatThrownBy(() -> service.create(member, key, create))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.TIMEOUT));
        assertThat(count()).isEqualTo(30);
        assertThat(service.create(member, key, create).remainingCount()).isEqualTo(29);
    }

    @Test
    void exhaustedAccountNeverSendsToModel() {
        count();
        jdbc.sql("UPDATE monthly_usage SET used_count=base_count WHERE member_id=?")
                .param(member)
                .update();
        assertThatThrownBy(() -> service.create(member, key, create))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e ->
                                assertThat(e.getErrorCode().getCode())
                                        .isEqualTo("USAGE_LIMIT_EXCEEDED"));
        verify(model, never()).generate(any());
        assertThat(count()).isZero();
    }

    @Test
    void acceptedReplySwitchControlsWhatIsSent() {
        long store =
                jdbc.sql("INSERT INTO store(member_id) VALUES (?) RETURNING id")
                        .param(member)
                        .query(Long.class)
                        .single();
        jdbc.sql("INSERT INTO reply(store_id,request_key,content) VALUES (?,?,?)")
                .params(store, UUID.randomUUID(), "철수님 010-1234-5678 찾아주셔서 감사합니다!")
                .update();
        jdbc.sql("INSERT INTO tone_profile(member_id,use_accepted_replies) VALUES (?,false)")
                .param(member)
                .update();
        Create personal = new Create(REVIEW, 5, Tone.PERSONAL);
        assertThatThrownBy(() -> service.create(member, key, personal))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(model);
        jdbc.sql("UPDATE tone_profile SET use_accepted_replies=true WHERE member_id=?")
                .param(member)
                .update();
        service.create(member, key, personal);
        verify(model).generate(argThat(i -> i.examples().equals(List.of("찾아주셔서 감사합니다!"))));
    }

    @Test
    void masksEntireAcceptedReplyBeforeLimitingExamples() {
        long store =
                jdbc.sql("INSERT INTO store(member_id) VALUES (?) RETURNING id")
                        .param(member)
                        .query(Long.class)
                        .single();
        String prefix = "가".repeat(396) + " ";
        String reply = prefix + "홍길동님 닉네임: 예시123 주문번호: AB-123 🙂감사합니다!";
        jdbc.sql("INSERT INTO reply(store_id,request_key,content) VALUES (?,?,?)")
                .params(store, UUID.randomUUID(), Normalizer.normalize(reply, Normalizer.Form.NFD))
                .update();
        jdbc.sql("INSERT INTO tone_profile(member_id,use_accepted_replies) VALUES (?,true)")
                .param(member)
                .update();

        service.create(member, key, new Create(REVIEW, 5, Tone.PERSONAL));
        verify(model).generate(argThat(i -> i.examples().equals(List.of(prefix + "🙂감사"))));
    }

    @Test
    void sameMaskedTextIsNotTheSameReview() {
        String first = REVIEW + "\n주소: 예시로 123 맛있어요";
        String other = REVIEW + "\n주소: 예시로 123 맛없어요";
        long id = service.create(member, key, new Create(first, 5, Tone.POLITE)).generationId();
        assertThatThrownBy(() ->
                        service.regenerate(
                                member, id, new Regenerate(other, 1, Tone.SIMPLE, null, null)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.MISMATCH));
        verify(model).generate(argThat(i -> i.review().equals(REVIEW)));
        assertThat(count()).isEqualTo(29);
    }

    @Autowired MockMvc mvc;
    @Autowired GenerationService service;
    @Autowired JdbcClient jdbc;
    @Autowired UsageQueryService usage;
    @Autowired com.umc.reply.domain.generation.service.ToneService tones;
    @MockitoBean ReplyModel model;
    long member;
    UUID key = UUID.randomUUID();
    static final String URL = "/api/v1/generations";
    static final String REVIEW = "포장이 정말 깔끔했어요";
    final Create create = new Create(REVIEW, 5, Tone.FRIENDLY);
    final Result praise =
            new Result(
                    Situation.PRAISE,
                    false,
                    List.of(),
                    List.of(),
                    List.of(new Draft(null, "고맙습니다!", List.of())),
                    List.of());

    long newMember() {
        return jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                .query(Long.class)
                .single();
    }

    @BeforeEach
    void setup() {
        member = newMember();
        when(model.generate(any())).thenReturn(praise);
    }

    int count() {
        return usage.getMyUsage(member).remainingCount();
    }

    @Test
    void controllerUsesLoginAndRequiresUuid() throws Exception {
        var auth = jwt().jwt(j -> j.subject("" + member));
        String body = "{\"review\":\"포장이 정말 깔끔했어요\",\"tone\":\"FRIENDLY\"}";
        mvc.perform(post(URL).contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(URL).with(auth).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post(URL)
                                .with(auth)
                                .header("Idempotency-Key", key)
                                .contentType("application/json")
                                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remainingCount").value(29))
                .andExpect(jsonPath("$.data.candidates[0].content").value("고맙습니다!"));
    }

    @Test
    void reuseAndRegenerateChargeOnce() {
        long id = service.create(member, key, create).generationId();
        assertThat(service.create(member, key, create).generationId()).isEqualTo(id);
        var polished = service.polish(member, UUID.randomUUID(), new Polish("감사드려요", REVIEW, id));
        assertThat(polished.generationId()).isEqualTo(id);
        assertThat(polished.remainingCount()).isEqualTo(29);
        var retry = service.polish(member, UUID.randomUUID(), new Polish("감사드려요", REVIEW, id));
        assertThat(retry).isEqualTo(polished);
        verify(model, times(2)).generate(any());
        assertThatThrownBy(() ->
                        service.polish(member, UUID.randomUUID(), new Polish("다른 초안", REVIEW, id)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.MISMATCH));
        assertThat(
                        service.regenerate(
                                        member,
                                        id,
                                        new Regenerate(REVIEW, 5, Tone.SIMPLE, null, null))
                                .generationId())
                .isEqualTo(id);
        assertThat(service.create(member, UUID.randomUUID(), create).remainingCount())
                .isEqualTo(29);
        assertThatThrownBy(() -> service.create(member, key, new Create(REVIEW, 4, Tone.POLITE)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.DUPLICATE));
        assertThat(count()).isEqualTo(29);
    }

    @Test
    void failureAndRetryAndFreeFailure() {
        when(model.generate(any()))
                .thenThrow(new BusinessException(GenerationErrorCode.TIMEOUT))
                .thenReturn(praise)
                .thenThrow(new BusinessException(GenerationErrorCode.FAILED));
        assertThatThrownBy(() -> service.create(member, key, create))
                .isInstanceOf(BusinessException.class);
        assertThat(count()).isEqualTo(30);
        long id = service.create(member, key, create).generationId();
        assertThatThrownBy(() ->
                        service.regenerate(
                                member, id, new Regenerate(REVIEW, null, Tone.POLITE, null, null)))
                .isInstanceOf(BusinessException.class);
        assertThat(count()).isEqualTo(29);
        assertThat(
                        jdbc.sql("SELECT status FROM generation WHERE id=?")
                                .param(id)
                                .query(String.class)
                                .single())
                .isEqualTo("SUCCEEDED");
    }

    @Test
    void rejectWrongOwnerAndChangedReview() {
        long id = service.create(member, key, create).generationId();
        long other = newMember();
        assertThatThrownBy(() ->
                        service.regenerate(
                                other, id, new Regenerate(REVIEW, 5, Tone.SIMPLE, null, null)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.NOT_FOUND));
        assertThatThrownBy(() ->
                        service.regenerate(
                                member, id, new Regenerate("다른 고객 리뷰", 5, Tone.POLITE, null, null)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.MISMATCH));
        verify(model, times(1)).generate(any());
    }

    @Test
    void maskAndReadPersonalExamplesAndNotices() {
        long store =
                jdbc.sql("INSERT INTO store(member_id) VALUES (?) RETURNING id")
                        .param(member)
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        "INSERT INTO store_notice(store_id,content,insertion,pinned,sort_order) VALUES (?, '월요일 휴무','EVERY_REPLY',true,1)")
                .param(store)
                .update();
        var sample = tones.addSample(member, "홍길동@example.com 철수님 늘 고맙습니다!");
        assertThat(sample.content()).isEqualTo("늘 고맙습니다!");
        jdbc.sql("INSERT INTO store_banned_word(store_id,word) VALUES (?, '고맙습니다')")
                .param(store)
                .update();
        when(model.generate(any()))
                .thenAnswer(call -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isFalse();
                    Input input = call.getArgument(0);
                    assertThat(input.review()).isEqualTo(REVIEW);
                    assertThat(input.examples()).containsExactly("늘 고맙습니다!");
                    return praise;
                });
        var result =
                service.create(
                        member,
                        key,
                        new Create(
                                "닉네임:테스트 010-1234-5678 010\n1234\n5678 연락처: 010 - 1234 - 5678 (010) 1234-5678 example.name+test@example.com "
                                        + REVIEW,
                                5,
                                Tone.PERSONAL));
        assertThat(result.candidates().getFirst().content()).endsWith("월요일 휴무");
        assertThat(result.candidates().getFirst().warnings().getFirst().type())
                .isEqualTo(Risk.BANNED_WORD);
    }

    @Test
    void invalidReviewDoesNotCallProvider() {
        for (String review : List.of("https://example.com", "1234567", "  ", "테스트".repeat(400))) {
            assertThatThrownBy(() ->
                            service.create(member, key, new Create(review, null, Tone.SIMPLE)))
                    .isInstanceOf(BusinessException.class);
        }
        assertThatThrownBy(
                        () -> service.create(member, key, new Create(REVIEW, null, Tone.PERSONAL)))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(model);
        assertThat(count()).isEqualTo(30);
    }

    @Test
    void urgentNeedsThreeStrategiesOrRefund() {
        var reply =
                new Result(
                        Situation.SEVERE,
                        false,
                        List.of(Cause.HYGIENE),
                        List.of(Urgency.HYGIENE),
                        List.of(
                                new Draft(Strategy.APOLOGY_CONTACT, "많이 놀라셨겠어요.", List.of()),
                                new Draft(Strategy.APOLOGY_EXPLAIN, "죄송합니다.", List.of()),
                                new Draft(Strategy.APOLOGY_IMPROVE, "바로 점검하겠습니다.", List.of())),
                        List.of());
        when(model.generate(any()))
                .thenReturn(
                        new Result(
                                Situation.SEVERE,
                                false,
                                List.of(),
                                List.of(),
                                praise.candidates(),
                                List.of()))
                .thenReturn(reply);
        assertThatThrownBy(() -> service.create(member, key, create))
                .isInstanceOf(BusinessException.class);
        assertThat(count()).isEqualTo(30);
        var result = service.create(member, key, create);
        assertThat(result.candidates()).hasSize(3);
        assertThat(result.candidates().getFirst().content()).contains("가게로 문의");
        assertThat(result.urgent()).isTrue();
        assertThat(result.candidates())
                .extracting(c -> c.strategy())
                .containsExactly(
                        Strategy.APOLOGY_CONTACT,
                        Strategy.APOLOGY_IMPROVE,
                        Strategy.APOLOGY_EXPLAIN);
    }

    @Test
    void ordinaryComplaintUsesDesignOrderEvenIfDraftsAreShuffled() {
        var drafts =
                List.of(
                        new Draft(Strategy.APOLOGY_CONTACT, "죄송합니다.", List.of()),
                        new Draft(Strategy.APOLOGY_EXPLAIN, "상자가 눌려 아쉬우셨겠어요.", List.of()),
                        new Draft(Strategy.APOLOGY_IMPROVE, "포장을 더 꼼꼼히 점검하겠습니다.", List.of()));
        var causes = List.of(Cause.PACKAGING);
        when(model.generate(any()))
                .thenReturn(
                        new Result(
                                Situation.COMPLAINT, false, causes, List.of(), drafts, List.of()));
        var initial = service.create(member, key, create);
        var again =
                service.regenerate(
                        member,
                        initial.generationId(),
                        new Regenerate(REVIEW, 3, Tone.POLITE, Situation.COMPLAINT, causes));
        for (var output : List.of(initial, again)) {
            assertThat(output.candidates())
                    .extracting(c -> c.strategy())
                    .containsExactly(
                            Strategy.APOLOGY_IMPROVE,
                            Strategy.APOLOGY_EXPLAIN,
                            Strategy.APOLOGY_CONTACT);
            assertThat(output.candidates().getLast().content()).contains("가게로 문의");
            assertThat(output.remainingCount()).isEqualTo(29);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {50, 51})
    void polishSendsTheFullTextForToolbarOrCard(int length) throws Exception {
        String content = "감사 " + "가".repeat(length - 3);
        when(model.generate(any()))
                .thenReturn(
                        new Result(
                                null,
                                false,
                                List.of(),
                                List.of(),
                                List.of(new Draft(null, content, List.of())),
                                List.of()));
        mvc.perform(
                        post(URL + "/polish")
                                .with(jwt().jwt(j -> j.subject("" + member)))
                                .header("Idempotency-Key", key)
                                .contentType("application/json")
                                .content("{\"text\":\"찾아주셔서 감사합니다\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value(content))
                .andExpect(jsonPath("$.data.causes").isEmpty())
                .andExpect(jsonPath("$.data.urgent").value(false))
                .andExpect(jsonPath("$.data.remainingCount").value(29));
        verify(model)
                .generate(
                        argThat(i ->
                                i.tone() == Tone.POLITE
                                        && i.review() == null
                                        && i.examples().isEmpty()));
    }

    @Test
    void polishWithReviewTiesRetryToOriginalDraftWithoutChangingMonthlyUsage() {
        String text = "감사해요 (010) 1234-5678";
        var initial = new Polish(text, REVIEW, null);
        var first = service.polish(member, key, initial);
        long id = first.generationId();
        assertThat(service.polish(member, key, initial)).isEqualTo(first);
        assertThat(service.polish(member, UUID.randomUUID(), initial).content())
                .isEqualTo(first.content());
        var retry = service.polish(member, UUID.randomUUID(), new Polish(text, REVIEW, id));
        assertThat(retry.generationId()).isEqualTo(id);
        assertThatThrownBy(() ->
                        service.polish(member, UUID.randomUUID(), new Polish("다른 초안", REVIEW, id)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.MISMATCH));
        verify(model).generate(argThat(i -> i.text().equals("감사해요")));
        verify(model).generate(any());
        var fresh = service.polish(member, UUID.randomUUID(), new Polish("다른 초안", REVIEW, null));
        verify(model, times(2)).generate(any());
        assertThat(fresh.generationId()).isNotEqualTo(id);
        assertThat(fresh.remainingCount()).isEqualTo(29);
    }

    @Test
    void polishFirstWithAndWithoutReview() {
        assertThat(service.polish(member, key, new Polish("감사함", REVIEW, null)).situation())
                .isEqualTo(Situation.PRAISE);
        assertThat(service.create(member, UUID.randomUUID(), create).remainingCount())
                .isEqualTo(29);
        when(model.generate(any()))
                .thenReturn(
                        new Result(
                                null, false, List.of(), List.of(), praise.candidates(), List.of()));
        var first = service.polish(member, UUID.randomUUID(), new Polish("고마움", null, null));
        assertThat(first.remainingCount()).isEqualTo(28);
        assertThatThrownBy(() -> service.polish(member, key, new Polish("다른 초안", REVIEW, null)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.DUPLICATE));
        assertThat(
                        service.polish(
                                        member,
                                        UUID.randomUUID(),
                                        new Polish("고마움", null, first.generationId()))
                                .remainingCount())
                .isEqualTo(28);
        assertThatThrownBy(() ->
                        service.polish(
                                member,
                                UUID.randomUUID(),
                                new Polish("다른 초안", null, first.generationId())))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GenerationErrorCode.MISMATCH));
        assertThat(count()).isEqualTo(28);
        verify(model, times(3)).generate(any());
    }

    @Test
    void polishHonorsPersonalToneAndDoesNotAttachNotices() {
        long store =
                jdbc.sql("INSERT INTO store(member_id,notice_enabled) VALUES (?,true) RETURNING id")
                        .param(member)
                        .query(Long.class)
                        .single();
        jdbc.sql(
                        "INSERT INTO store_notice(store_id,content,insertion,pinned,sort_order) VALUES (?, '월요일 휴무','EVERY_REPLY',true,1)")
                .param(store)
                .update();
        jdbc.sql(
                        "INSERT INTO tone_profile(member_id,selected_tone,use_accepted_replies) VALUES (?, 'PERSONAL',false)")
                .param(member)
                .update();
        jdbc.sql("INSERT INTO tone_sample(member_id,content) VALUES (?, '철수님 늘 고맙습니다!')")
                .param(member)
                .update();
        var polish = new Polish("어머님과 또 오세요. 두 배로 100% 보답하겠습니다!", REVIEW, null);
        var result = service.polish(member, key, polish);
        assertThat(service.polish(member, key, polish)).isEqualTo(result);
        verify(model)
                .generate(
                        argThat(i ->
                                i.tone() == Tone.PERSONAL
                                        && i.text().equals(polish.text())
                                        && i.examples().equals(List.of("늘 고맙습니다!"))
                                        && i.relatedNotices().isEmpty()));
        assertThat(result.content()).isEqualTo("고맙습니다!");
        jdbc.sql("UPDATE store_notice SET content='화요일 휴무' WHERE store_id=?").param(store).update();
        assertThat(service.polish(member, key, polish).content()).isEqualTo("고맙습니다!");
        verify(model, times(2)).generate(any());
    }

    @Test
    void fractionalIdCannotSelectAnotherGeneration() throws Exception {
        mvc.perform(
                        post(URL + "/polish")
                                .with(jwt().jwt(j -> j.subject("" + member)))
                                .header("Idempotency-Key", key)
                                .contentType("application/json")
                                .content("{\"text\":\"고마워요\",\"generationId\":1.5}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(model);
    }

    @Test
    void blankPolishDoesNotCallModelAndTimeoutRefunds() throws Exception {
        mvc.perform(
                        post(URL + "/polish")
                                .with(jwt().jwt(j -> j.subject("" + member)))
                                .header("Idempotency-Key", key)
                                .contentType("application/json")
                                .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(model);
        when(model.generate(any())).thenThrow(new BusinessException(GenerationErrorCode.TIMEOUT));
        assertThatThrownBy(() -> service.polish(member, key, new Polish("정말 고마움", null, null)))
                .isInstanceOf(BusinessException.class);
        assertThat(count()).isEqualTo(30);
    }

    @Test
    void ordinaryRepliesSurviveMasking() {
        for (String phrase :
                List.of(
                        "두 배로 100% 보답하겠습니다!",
                        "가격은 그대로 9,900원입니다", "어머님과 또 오세요", "따님과 또 오세요", "두 배로 100 % 보답하겠습니다!")) {
            when(model.generate(any()))
                    .thenReturn(
                            new Result(
                                    Situation.PRAISE,
                                    false,
                                    List.of(),
                                    List.of(),
                                    List.of(new Draft(null, phrase, List.of())),
                                    List.of()));
            var reply =
                    service.create(
                            member,
                            UUID.randomUUID(),
                            new Create(REVIEW + phrase, 5, Tone.FRIENDLY));
            assertThat(reply.candidates().getFirst().content()).isEqualTo(phrase);
        }
    }

    @Test
    void sameConditionsReuseFirstReplyAcrossKeysAndRegeneration() {
        var first = service.create(member, key, create);
        assertThat(service.create(member, key, create)).isEqualTo(first);
        var again = service.create(member, UUID.randomUUID(), create);
        assertThat(again.candidates()).isEqualTo(first.candidates());
        assertThat(
                        service.regenerate(
                                member,
                                first.generationId(),
                                new Regenerate(REVIEW, 5, Tone.FRIENDLY, null, null)))
                .isEqualTo(first);
        verify(model, times(1)).generate(any());
        assertThat(count()).isEqualTo(29);
        service.create(newMember(), UUID.randomUUID(), create);
        service.create(member, UUID.randomUUID(), new Create(REVIEW, 4, Tone.FRIENDLY));
        service.create(member, UUID.randomUUID(), new Create(REVIEW, 5, Tone.POLITE));
        service.regenerate(
                member,
                first.generationId(),
                new Regenerate(REVIEW, 5, Tone.FRIENDLY, Situation.PRAISE, List.of()));
        verify(model, times(5)).generate(any());
        service.create(member, UUID.randomUUID(), new Create("다른 리뷰예요", 5, Tone.FRIENDLY));
        assertThat(service.create(member, key, create).remainingCount()).isEqualTo(28);
        verify(model, times(6)).generate(any());
    }

    @Test
    void storeAndPersonalContextInvalidateCache() {
        long store =
                jdbc.sql("INSERT INTO store(member_id) VALUES (?) RETURNING id")
                        .param(member)
                        .query(Long.class)
                        .single();
        tones.addSample(member, "첫 번째 예시입니다");
        var personal = new Create(REVIEW, 5, Tone.PERSONAL);
        service.create(member, key, personal);
        service.create(member, key, personal);
        verify(model, times(1)).generate(any());
        tones.addSample(member, "두 번째 예시입니다");
        service.create(member, key, personal);
        jdbc.sql("UPDATE store SET name='새 가게',category='CAFE' WHERE id=?").param(store).update();
        service.create(member, key, personal);
        jdbc.sql(
                        "INSERT INTO store_notice(store_id,content,insertion,pinned,sort_order) VALUES (?, '금요일 휴무','EVERY_REPLY',true,1)")
                .param(store)
                .update();
        assertThat(service.create(member, key, personal).candidates().getFirst().content())
                .endsWith("금요일 휴무");
        jdbc.sql("INSERT INTO store_banned_word(store_id,word) VALUES (?, '고맙습니다')")
                .param(store)
                .update();
        assertThat(
                        service.create(member, key, personal)
                                .candidates()
                                .getFirst()
                                .warnings()
                                .getFirst()
                                .type())
                .isEqualTo(Risk.BANNED_WORD);
        verify(model, times(5)).generate(any());
        var standard = UUID.randomUUID();
        service.create(member, standard, create);
        service.create(member, standard, create);
        var sample = tones.addSample(member, "세 번째 예시입니다");
        service.create(member, standard, create);
        tones.updateSample(member, sample.id(), "변경한 말투 예시입니다");
        service.create(member, standard, create);
        verify(model, times(8)).generate(any());
    }

    @Test
    void newKeyWhileGeneratingDoesNotStartAnotherCall() {
        when(model.generate(any()))
                .thenAnswer(call -> {
                    assertThatThrownBy(() -> service.create(member, UUID.randomUUID(), create))
                            .isInstanceOfSatisfying(
                                    BusinessException.class,
                                    e ->
                                            assertThat(e.getErrorCode())
                                                    .isEqualTo(GenerationErrorCode.IN_PROGRESS));
                    return praise;
                });
        service.create(member, key, create);
        verify(model, times(1)).generate(any());
        assertThat(count()).isEqualTo(29);
    }

    @Test
    void cacheExpiresAndIsDeletedWithMember() {
        service.create(member, key, create);
        assertThat(
                        jdbc.sql("SELECT result::text FROM generation_cache WHERE member_id=?")
                                .param(member)
                                .query(String.class)
                                .single())
                .doesNotContain(REVIEW)
                .contains("고맙습니다!");
        expireCache();
        service.create(member, key, create);
        verify(model, times(2)).generate(any());
        expireCache();
        ledger.recover();
        assertThat(cacheCount()).isZero();
        service.create(member, key, create);
        assertThat(cacheCount()).isOne();
        jdbc.sql("DELETE FROM member WHERE id=?").param(member).update();
        assertThat(cacheCount()).isZero();
    }

    private void expireCache() {
        jdbc.sql(
                        "UPDATE generation_cache SET expires_at=now()-interval '1 second' WHERE member_id=?")
                .param(member)
                .update();
    }

    private int cacheCount() {
        return jdbc.sql("SELECT count(*) FROM generation_cache WHERE member_id=?")
                .param(member)
                .query(Integer.class)
                .single();
    }
}
