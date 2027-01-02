package com.umc.reply.domain.admin.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 같은 아이디와 IP의 로그인 시도를 5번으로 제한한다. 서버 메모리에만 두므로 재시작하면 초기화된다. */
@Component
@RequiredArgsConstructor
public class AdminLoginLimiter {

    private static final int MAX_ATTEMPTS = 5;
    private static final Duration BLOCK_TIME = Duration.ofMinutes(10);

    private final Map<Key, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    /** 동시에 시도해도 5번을 넘지 않도록 비밀번호를 확인하기 전에 센다. */
    public boolean tryAttempt(String loginId, String ip) {
        Instant now = clock.instant();
        attempts.values().removeIf(attempt -> !attempt.expiresAt().isAfter(now));
        Attempts current =
                attempts.merge(
                        new Key(loginId, ip),
                        new Attempts(1, now.plus(BLOCK_TIME)),
                        (old, first) ->
                                old.count() >= MAX_ATTEMPTS
                                        ? new Attempts(MAX_ATTEMPTS + 1, old.expiresAt())
                                        : new Attempts(old.count() + 1, first.expiresAt()));
        return current.count() <= MAX_ATTEMPTS;
    }

    public void reset(String loginId, String ip) {
        attempts.remove(new Key(loginId, ip));
    }

    private record Key(String loginId, String ip) {}

    private record Attempts(int count, Instant expiresAt) {}
}
