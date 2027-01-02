package com.umc.reply.domain.member.service.command;

import com.umc.reply.domain.member.entity.Member;
import com.umc.reply.domain.member.repository.MemberRepository;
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
}
