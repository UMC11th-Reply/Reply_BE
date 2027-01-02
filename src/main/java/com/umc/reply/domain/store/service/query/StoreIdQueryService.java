package com.umc.reply.domain.store.service.query;

import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreIdQueryService {

    private final JdbcClient jdbc;

    /** 가입할 때 가게가 만들어지므로, 가게가 없으면 탈퇴한 회원의 토큰으로 본다. */
    public long getMyStoreId(long memberId) {
        return jdbc.sql("SELECT id FROM store WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    /** 가게 주인의 회원 번호 */
    public long getMemberId(long storeId) {
        return jdbc.sql("SELECT member_id FROM store WHERE id = ?")
                .param(storeId)
                .query(Long.class)
                .single();
    }
}
