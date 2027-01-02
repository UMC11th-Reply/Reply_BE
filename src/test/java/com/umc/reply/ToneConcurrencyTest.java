package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;

import com.umc.reply.domain.generation.service.ToneService;
import com.umc.reply.global.exception.BusinessException;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ToneConcurrencyTest {
    @Autowired private ToneService service;
    @Autowired private JdbcClient jdbc;

    @Test
    void concurrentRequestsCannotTakeTheSameLastSlot() throws Exception {
        long memberId =
                jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                        .query(Long.class)
                        .single();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 1; i <= 19; i++) service.addSample(memberId, "답글 " + i);
            var start = new CyclicBarrier(2);
            var first = pool.submit(() -> tryAdd(memberId, "감사합니다!", start));
            var second = pool.submit(() -> tryAdd(memberId, "또 뵙겠습니다!", start));
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("OK", "TONE_SAMPLE_LIMIT_EXCEEDED");
            assertThat(service.get(memberId).samples()).hasSize(20);
        } finally {
            jdbc.sql("DELETE FROM member WHERE id = ?").param(memberId).update();
        }
    }

    private String tryAdd(long memberId, String content, CyclicBarrier start) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            service.addSample(memberId, content);
            return "OK";
        } catch (BusinessException e) {
            return e.getErrorCode().getCode();
        }
    }
}
