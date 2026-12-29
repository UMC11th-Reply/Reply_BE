package com.umc.reply.domain.reply.service.query;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AcceptedReplyQueryService {
    private final JdbcClient jdbc;

    /** 채택된 답글 본문을 설정 조회로 노출하지 않는다. */
    public boolean existsForMember(long memberId) {
        return jdbc.sql(
                        """
                        SELECT EXISTS (
                            SELECT 1 FROM reply r
                            JOIN store s ON s.id = r.store_id
                            WHERE s.member_id = ?
                        )
                        """)
                .param(memberId)
                .query(Boolean.class)
                .single();
    }
}
