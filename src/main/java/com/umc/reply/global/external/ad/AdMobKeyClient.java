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
    private static final Duration MIN_REFRESH_INTERVAL = Duration.ofMinutes(1);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final String keyUrl;
    private final Clock clock;
    private final RestClient restClient;

    private Map<Long, PublicKey> keys = Map.of();
    private Instant fetchedAt = Instant.EPOCH;

    public AdMobKeyClient(@Value("${reply.admob.key-url}") String keyUrl, Clock clock) {
        this.keyUrl = keyUrl;
        this.clock = clock;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    /** 모르는 키 번호면 키가 바뀐 것일 수 있어 다시 받는다. 가짜 요청이 몰려도 1분에 한 번만 받는다. */
    public synchronized Optional<PublicKey> find(long keyId) {
        Duration age = Duration.between(fetchedAt, clock.instant());
        boolean unknown = !keys.containsKey(keyId) && age.compareTo(MIN_REFRESH_INTERVAL) >= 0;
        if (unknown || age.compareTo(MAX_AGE) >= 0) {
            keys = fetch();
            fetchedAt = clock.instant();
        }
        return Optional.ofNullable(keys.get(keyId));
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

    private record KeyList(List<Key> keys) {}

    private record Key(long keyId, String base64) {}
}
