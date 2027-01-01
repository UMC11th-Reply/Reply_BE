package com.umc.reply.global.external.ad;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** AdMob 공개 키를 받아 둔다. 키는 바뀔 수 있어 24시간까지만 쓴다. */
@Component
public class AdMobKeyClient {

    private static final Duration MAX_AGE = Duration.ofHours(24);
    // 캐시 직후 키가 교체돼도 1초 간격의 재전송 5회 안에 새 키를 조회한다.
    private static final Duration MIN_REFRESH_INTERVAL = Duration.ofSeconds(3);
    // AdMob은 실패하면 1초 간격으로 다시 보내므로 그보다 짧게 쉰다.
    private static final Duration FAILURE_INTERVAL = Duration.ofMillis(500);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final String keyUrl;
    private final Clock clock;
    private final RestClient restClient;

    private volatile CachedKeys cached = new CachedKeys(Map.of(), Instant.EPOCH);
    private Instant failedAt = Instant.EPOCH;

    public AdMobKeyClient(@Value("${reply.admob.key-url}") String keyUrl, Clock clock) {
        this.keyUrl = keyUrl;
        this.clock = clock;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    /** 받아 둔 키는 기다리지 않고 바로 돌려준다. */
    public Optional<PublicKey> find(long keyId) {
        CachedKeys current = cached;
        if (current.keys().containsKey(keyId) && age(current).compareTo(MAX_AGE) < 0) {
            return Optional.of(current.keys().get(keyId));
        }
        return refreshAndFind(keyId);
    }

    /** 모르는 키 번호면 키가 바뀐 것일 수 있어 다시 받는다. 키 번호가 달라도 갱신 간격은 공유한다. */
    private synchronized Optional<PublicKey> refreshAndFind(long keyId) {
        Duration age = age(cached);
        boolean unknown =
                !cached.keys().containsKey(keyId) && age.compareTo(MIN_REFRESH_INTERVAL) >= 0;
        if (unknown || age.compareTo(MAX_AGE) >= 0) {
            refresh();
        }
        return Optional.ofNullable(cached.keys().get(keyId));
    }

    private void refresh() {
        if (Duration.between(failedAt, clock.instant()).compareTo(FAILURE_INTERVAL) < 0) {
            throw new IllegalStateException("AdMob 공개 키를 방금 받지 못했습니다.");
        }
        try {
            cached = new CachedKeys(fetch(), clock.instant());
        } catch (RuntimeException e) {
            failedAt = clock.instant();
            throw e;
        }
    }

    private Duration age(CachedKeys keys) {
        return Duration.between(keys.fetchedAt(), clock.instant());
    }

    private Map<Long, PublicKey> fetch() {
        KeyList response = restClient.get().uri(keyUrl).retrieve().body(KeyList.class);
        if (response == null || response.keys() == null) {
            throw new IllegalStateException("AdMob 공개 키를 받지 못했습니다.");
        }
        Map<Long, PublicKey> fetched = new HashMap<>();
        response.keys().forEach(key -> fetched.put(key.keyId(), parse(key.base64())));
        return fetched;
    }

    private PublicKey parse(String base64) {
        try {
            byte[] encoded = Base64.getDecoder().decode(base64);
            return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AdMob 공개 키를 읽지 못했습니다.", e);
        }
    }

    private record CachedKeys(Map<Long, PublicKey> keys, Instant fetchedAt) {}

    private record KeyList(List<Key> keys) {}

    private record Key(long keyId, String base64) {}
}
