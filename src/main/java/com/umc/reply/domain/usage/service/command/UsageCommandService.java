package com.umc.reply.domain.usage.service.command;

import com.umc.reply.domain.usage.entity.MonthlyUsage;
import com.umc.reply.domain.usage.enums.UsageStatus;
import com.umc.reply.domain.usage.event.AdRewardedEvent;
import com.umc.reply.domain.usage.event.UsageConfirmedEvent;
import com.umc.reply.domain.usage.exception.UsageErrorCode;
import com.umc.reply.domain.usage.repository.MonthlyUsageRepository;
import com.umc.reply.domain.usage.repository.UsageHistoryRepository;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI를 부르기 전에 reserve, 성공하면 confirm, 실패하거나 시간이 넘으면 cancel을 부른다.
 *
 * <p>모두 같은 생성으로 여러 번 불러도 한 번만 처리한다. 회원의 이번 달 줄을 잠그므로 AI 호출은 트랜잭션 밖에서 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class UsageCommandService {

    private static final int AD_REWARD_AMOUNT = 5;

    private final MonthlyUsageRepository monthlyUsageRepository;
    private final UsageHistoryRepository usageHistoryRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    /** 1회를 잡는다. 이번 달에 이미 차감한 리뷰면 잡지 않는다. 생성 요청이 먼저 저장돼 있어야 한다. */
    public void reserve(long memberId, long generationId) {
        long usageId =
                lockThisMonth(memberId)
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        if (usageHistoryRepository.existsChargedForSameReview(usageId, generationId)
                || usageHistoryRepository.reserve(usageId, generationId, clock.instant()) == 0) {
            return;
        }
        if (monthlyUsageRepository.use(usageId) == 0) {
            throw new BusinessException(UsageErrorCode.LIMIT_EXCEEDED);
        }
    }

    /** 잡아 둔 1회를 확정한다. 같은 리뷰의 다른 생성이 먼저 확정됐으면 돌려준다. */
    public void confirm(long generationId) {
        lockReserved(generationId)
                .ifPresent(usageId -> {
                    if (usageHistoryRepository.existsChargedForSameReview(usageId, generationId)) {
                        giveBack(usageId, generationId);
                    } else if (finish(usageId, generationId, UsageStatus.CONFIRMED)) {
                        usageHistoryRepository.increaseDailyReplyCount(LocalDate.now(clock));
                        publishConfirmed(usageId, generationId);
                    }
                });
    }

    /** 잡아 둔 1회를 돌려준다. 이미 확정했거나 돌려줬으면 그대로 둔다. */
    public void cancel(long generationId) {
        lockReserved(generationId).ifPresent(usageId -> giveBack(usageId, generationId));
    }

    /** 광고 보상 5회를 더한다. 이미 준 거래 번호이거나 없는 회원이면 더하지 않고 false를 돌려준다. */
    public boolean rewardAd(long memberId, String transactionId) {
        Optional<Long> usageId = lockThisMonth(memberId);
        if (usageId.isEmpty()) {
            return false;
        }
        long id = usageId.get();
        Optional<Long> adRewardId =
                monthlyUsageRepository.insertAdReward(
                        id, transactionId, AD_REWARD_AMOUNT, clock.instant());
        if (adRewardId.isEmpty()) {
            return false;
        }
        monthlyUsageRepository.addAdCount(id, AD_REWARD_AMOUNT);
        eventPublisher.publishEvent(
                new AdRewardedEvent(
                        memberId, adRewardId.get(), monthlyUsageRepository.getRemainingCount(id)));
        return true;
    }

    /** 탈퇴한 달에 다시 가입한 회원이 전에 쓴 횟수와 광고로 받은 횟수를 이어받는다. 가입할 때 한 번 부른다. */
    public void carryOver(long memberId, YearMonth month, int usedCount, int adCount) {
        long usageId =
                lockMonth(memberId, month)
                        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        monthlyUsageRepository.carryOver(usageId, usedCount, adCount);
    }

    /** 탈퇴 기록에 남길 이번 달 횟수. 탈퇴가 끝날 때까지 바뀌지 않게 잠근다. */
    public MonthlyUsage lockForWithdrawal(long memberId) {
        return lockThisMonth(memberId)
                .flatMap(monthlyUsageRepository::findById)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    private Optional<Long> lockThisMonth(long memberId) {
        return lockMonth(memberId, YearMonth.now(clock));
    }

    private Optional<Long> lockMonth(long memberId, YearMonth month) {
        String yearMonth = month.toString();
        monthlyUsageRepository.insertIfAbsent(memberId, yearMonth);
        return monthlyUsageRepository.lockByMember(memberId, yearMonth);
    }

    /** 달이 바뀐 뒤에 끝나도 횟수를 잡은 달에서 처리한다. 차감하지 않은 생성이면 비어 있다. */
    private Optional<Long> lockReserved(long generationId) {
        return usageHistoryRepository
                .findMonthlyUsageId(generationId)
                .flatMap(monthlyUsageRepository::lockById);
    }

    /** 지난달에 잡은 횟수를 이번 달에 확정하면 남은 횟수를 알릴 필요가 없다. */
    private void publishConfirmed(long usageId, long generationId) {
        monthlyUsageRepository
                .findMemberId(usageId, YearMonth.now(clock).toString())
                .ifPresent(memberId ->
                        eventPublisher.publishEvent(
                                new UsageConfirmedEvent(
                                        memberId,
                                        generationId,
                                        monthlyUsageRepository.getRemainingCountAfterConfirmed(
                                                usageId))));
    }

    private void giveBack(long usageId, long generationId) {
        if (finish(usageId, generationId, UsageStatus.CANCELED)) {
            monthlyUsageRepository.giveBack(usageId);
        }
    }

    private boolean finish(long usageId, long generationId, UsageStatus status) {
        return usageHistoryRepository.finish(usageId, generationId, status.name()) == 1;
    }
}
