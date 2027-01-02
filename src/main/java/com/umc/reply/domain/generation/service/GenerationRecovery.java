package com.umc.reply.domain.generation.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
class GenerationRecovery {
    private final GenerationLedger ledger;

    @Scheduled(fixedDelay = 30000, initialDelay = 30000)
    public void releaseInterruptedCalls() {
        ledger.recover();
    }
}
