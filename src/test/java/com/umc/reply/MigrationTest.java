package com.umc.reply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class MigrationTest {
    @Autowired private JdbcClient jdbc;

    @Test
    void testMemberHasEmptyStoreAndNextMemberGetsNewId() {
        assertThat(
                        jdbc.sql("SELECT count(*) FROM store WHERE member_id = 1 AND name IS NULL")
                                .query(Long.class)
                                .single())
                .isEqualTo(1);
        assertThat(
                        jdbc.sql("INSERT INTO member DEFAULT VALUES RETURNING id")
                                .query(Long.class)
                                .single())
                .isGreaterThan(1);
    }
}
