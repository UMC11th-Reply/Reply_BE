package com.umc.reply.global.external.ad;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * AdMob 서버가 보낸 보상 콜백인지 서명으로 확인한다.
 *
 * @see <a href="https://developers.google.com/admob/android/ssv">AdMob 서버 측 확인</a>
 */
@Component
@RequiredArgsConstructor
public class AdMobVerifier {

    // signature와 key_id는 항상 이 순서로 맨 뒤에 오고, 그 앞이 모두 서명한 내용이다.
    private static final Pattern SIGNED_QUERY =
            Pattern.compile("(?s)(.+)&signature=([^&]+)&key_id=(\\d{1,18})");

    private final AdMobKeyClient adMobKeyClient;

    /** 받은 쿼리 문자열을 그대로 넘긴다. 서명이 틀리면 비어 있다. */
    public Optional<AdMobReward> verify(String rawQuery) {
        Matcher matcher = SIGNED_QUERY.matcher(decode(rawQuery));
        if (!matcher.matches()) {
            return Optional.empty();
        }
        String content = matcher.group(1);
        boolean valid =
                adMobKeyClient
                        .find(Long.parseLong(matcher.group(3)))
                        .filter(key -> isSigned(key, content, matcher.group(2)))
                        .isPresent();
        return valid ? parse(content) : Optional.empty();
    }

    /** AdMob은 퍼센트 인코딩을 푼 글에 서명한다. */
    private String decode(String rawQuery) {
        try {
            return rawQuery == null ? "" : new URI("?" + rawQuery).getQuery();
        } catch (URISyntaxException e) {
            return "";
        }
    }

    private boolean isSigned(PublicKey key, String content, String signature) {
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(key);
            verifier.update(content.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getUrlDecoder().decode(signature));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    /** 앱이 넣은 값에 '&transaction_id='를 숨겨 보상을 더 받지 못하게, 같은 이름이 두 번 나오면 받지 않는다. */
    private Optional<AdMobReward> parse(String content) {
        List<String> adUnits = values(content, "ad_unit");
        List<String> transactionIds = values(content, "transaction_id");
        List<String> userIds = values(content, "user_id");
        if (adUnits.size() != 1 || transactionIds.size() != 1 || userIds.size() > 1) {
            return Optional.empty();
        }
        return Optional.of(
                new AdMobReward(
                        adUnits.getFirst(),
                        transactionIds.getFirst(),
                        userIds.isEmpty() ? null : userIds.getFirst()));
    }

    private List<String> values(String content, String name) {
        String prefix = name + "=";
        return Arrays.stream(content.split("&"))
                .filter(param -> param.startsWith(prefix))
                .map(param -> param.substring(prefix.length()))
                .toList();
    }
}
