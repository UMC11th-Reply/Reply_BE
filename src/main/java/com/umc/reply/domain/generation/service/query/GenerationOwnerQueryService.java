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

    /** 남의 생성 기록도 없는 기록으로 답한다. */
    public void validateOwner(long memberId, long generationId) {
        boolean owned =
                jdbc.sql("SELECT EXISTS (SELECT 1 FROM generation WHERE id = ? AND member_id = ?)")
                        .params(generationId, memberId)
                        .query(Boolean.class)
                        .single();
        if (!owned) {
            throw new BusinessException(GenerationErrorCode.NOT_FOUND);
        }
    }
}
