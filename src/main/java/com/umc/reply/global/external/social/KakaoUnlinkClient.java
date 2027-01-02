package com.umc.reply.global.external.social;

import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/** 카카오 계정과 우리 앱의 연결을 끊는다. */
@Slf4j
@Component
public class KakaoUnlinkClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final String adminKey;
    private final String unlinkUrl;
    private final RestClient restClient;

    public KakaoUnlinkClient(
            @Value("${reply.social.kakao.admin-key}") String adminKey,
            @Value("${reply.social.kakao.unlink-url}") String unlinkUrl) {
        this.adminKey = adminKey;
        this.unlinkUrl = unlinkUrl;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    /** 외부 호출이므로 트랜잭션 밖에서 부른다. */
    public void unlink(String providerUserId) {
        if (!StringUtils.hasText(adminKey)) {
            log.warn("KAKAO_ADMIN_KEY가 없어 카카오 연결을 끊지 않았습니다.");
            return;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("target_id_type", "user_id");
        form.add("target_id", providerUserId);
        restClient
                .post()
                .uri(unlinkUrl)
                .header("Authorization", "KakaoAK " + adminKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }
}
