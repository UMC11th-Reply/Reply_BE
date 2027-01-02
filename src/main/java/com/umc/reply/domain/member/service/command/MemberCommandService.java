package com.umc.reply.domain.member.service.command;

import com.umc.reply.domain.member.dto.request.NotificationSettingsRequest;
import com.umc.reply.domain.member.entity.Member;
import com.umc.reply.domain.member.repository.MemberRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class MemberCommandService {

    private final MemberRepository memberRepository;
    private final Clock clock;

    /** 회원과 빈 가게를 만들고 회원 번호를 돌려준다. 가게 API는 가게가 없으면 탈퇴한 회원으로 본다. */
    public long create() {
        long memberId = memberRepository.save(new Member(clock.instant())).getId();
        memberRepository.insertEmptyStore(memberId);
        return memberId;
    }

    /** 보낸 값만 바꾼다. */
    public void changeSettings(long memberId, NotificationSettingsRequest request) {
        int updated =
                memberRepository.updateSettings(
                        memberId,
                        request.allAlert(),
                        request.creditAlert(),
                        request.serviceAlert(),
                        request.reportAlert());
        if (updated == 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    }
}
