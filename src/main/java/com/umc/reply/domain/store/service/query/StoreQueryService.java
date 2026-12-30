package com.umc.reply.domain.store.service.query;

import com.umc.reply.domain.store.dto.response.StoreResponse;
import com.umc.reply.domain.store.repository.StoreRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreQueryService {

    private final StoreRepository storeRepository;

    /** 가입할 때 가게가 만들어지므로, 가게가 없으면 탈퇴한 회원의 토큰으로 본다. */
    public StoreResponse getMyStore(long memberId) {
        return storeRepository
                .findByMemberId(memberId)
                .map(StoreResponse::from)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }
}
