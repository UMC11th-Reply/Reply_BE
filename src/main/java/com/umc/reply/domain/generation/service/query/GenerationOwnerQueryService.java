package com.umc.reply.domain.generation.service.query;

import com.umc.reply.domain.generation.exception.GenerationErrorCode;
import com.umc.reply.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GenerationOwnerQueryService {

    private final JdbcClient jdbc;

    /** 남의 기록과 생성 중이거나 실패한 기록도 없는 기록으로 답한다. */
    public void validateSucceeded(long memberId, long generationId) {
        boolean succeeded =
                jdbc.sql(
                                """
                                SELECT EXISTS (
                                    SELECT 1 FROM generation
                                    WHERE id = ? AND member_id = ? AND status = 'SUCCEEDED'
                                )
                                """)
                        .params(generationId, memberId)
                        .query(Boolean.class)
                        .single();
        if (!succeeded) {
            throw new BusinessException(GenerationErrorCode.NOT_FOUND);
        }
    }
}
