package com.umc.reply.domain.member.service.command;

import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.member.entity.WithdrawnMember;
import com.umc.reply.domain.member.repository.WithdrawnMemberRepository;
import com.umc.reply.domain.usage.entity.MonthlyUsage;
import com.umc.reply.domain.usage.service.command.UsageCommandService;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 탈퇴 기록. 탈퇴하고 다시 가입해 무료 횟수를 새로 받는 것을 막고, 그 달이 지나면 지운다. */
@Service
@RequiredArgsConstructor
@Transactional
public class WithdrawnMemberCommandService {

    private final WithdrawnMemberRepository withdrawnMemberRepository;
    private final UsageCommandService usageCommandService;
    private final SecretKey jwtSecretKey;
    private final Clock clock;

    public void record(SocialProvider provider, String providerUserId, MonthlyUsage usage) {
        Instant now = clock.instant();
        if (!usage.getYearMonth().equals(monthOf(now).toString())) {
            return; // 탈퇴하는 사이에 달이 바뀌었으면 이어받을 횟수가 없다.
        }
        withdrawnMemberRepository.save(
                new WithdrawnMember(
                        hash(provider, providerUserId),
                        usage.getUsedCount(),
                        usage.getAdCount(),
                        now));
    }

    /** 이번 달에 탈퇴했던 계정이면 횟수를 이어받는다. 가입한 뒤에는 기록이 필요 없어 지운다. */
    public void carryOver(long memberId, SocialProvider provider, String providerUserId) {
        withdrawnMemberRepository
                .findById(hash(provider, providerUserId))
                .ifPresent(withdrawn -> {
                    YearMonth month = monthOf(withdrawn.getWithdrawnAt());
                    if (month.equals(YearMonth.now(clock))) {
                        usageCommandService.carryOver(
                                memberId, month, withdrawn.getUsedCount(), withdrawn.getAdCount());
                    }
                    withdrawnMemberRepository.delete(withdrawn);
                });
    }

    /** 지난달 기록을 지운다. 1일에 서버가 꺼져 있었어도 남지 않게 매일 확인한다. */
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Seoul")
    public void deleteExpired() {
        withdrawnMemberRepository.deleteBefore(
                YearMonth.now(clock).atDay(1).atStartOfDay(clock.getZone()).toInstant());
    }

    private YearMonth monthOf(Instant time) {
        return YearMonth.from(time.atZone(clock.getZone()));
    }

    /** 한 달만 쓰는 값이라 키를 따로 두지 않는다. JWT_SECRET을 바꾸면 그 달의 기록은 이어지지 않는다. */
    private String hash(SocialProvider provider, String providerUserId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(jwtSecretKey);
            String identity = "withdrawn:" + provider + ":" + providerUserId;
            return HexFormat.of().formatHex(mac.doFinal(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
