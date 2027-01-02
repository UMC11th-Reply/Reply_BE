package com.umc.reply.domain.store.service.query;

import com.umc.reply.domain.store.dto.response.StoreResponse;
import com.umc.reply.domain.store.repository.StoreRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 가게와 목록을 나눠 읽는 사이에 저장돼도 같은 시점의 값을 돌려준다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class StoreQueryService {

    private final StoreRepository storeRepository;

    /** 가입할 때 가게가 만들어지므로, 가게가 없으면 탈퇴한 회원의 토큰으로 본다. */
    public StoreResponse getMyStore(long memberId) {
        return storeRepository
                .findByMemberId(memberId)
                .map(StoreResponse::from)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    /** 다른 도메인이 회원의 가게 번호만 필요할 때 부른다. 가게가 없으면 getMyStore와 같은 오류를 낸다. */
    public long getStoreId(long memberId) {
        return storeRepository
                .findIdByMemberId(memberId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }
}
