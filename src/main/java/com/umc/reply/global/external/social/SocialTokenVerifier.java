package com.umc.reply.global.external.social;

import com.umc.reply.domain.auth.enums.SocialProvider;
import com.umc.reply.domain.auth.exception.AuthErrorCode;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.security.Sha256;
import java.time.Duration;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/** Apple·카카오가 준 로그인 증명(idToken)이 우리 앱에 준 진짜 증명인지 확인한다. */
@Slf4j
@Component
public class SocialTokenVerifier {

    private final Provider apple;
    private final Provider kakao;

    public SocialTokenVerifier(
            @Value("${reply.social.apple.client-id}") String appleClientId,
            @Value("${reply.social.apple.issuer}") String appleIssuer,
            @Value("${reply.social.apple.key-url}") String appleKeyUrl,
            @Value("${reply.social.kakao.client-id}") String kakaoClientId,
            @Value("${reply.social.kakao.issuer}") String kakaoIssuer,
            @Value("${reply.social.kakao.key-url}") String kakaoKeyUrl) {
        this.apple = provider(appleClientId, appleIssuer, appleKeyUrl);
        this.kakao = provider(kakaoClientId, kakaoIssuer, kakaoKeyUrl);
    }

    /** Apple·카카오가 준 회원 번호를 돌려준다. */
    public String verify(SocialProvider socialProvider, String idToken, String nonce) {
        Provider provider = socialProvider == SocialProvider.APPLE ? apple : kakao;
        if (!StringUtils.hasText(provider.clientId())) {
            log.error("앱 번호가 없어 소셜 로그인을 할 수 없습니다: provider={}", socialProvider);
            throw new BusinessException(AuthErrorCode.SOCIAL_UNAVAILABLE);
        }
        Jwt jwt = decode(socialProvider, provider, idToken);
        // Apple은 앱이 해시한 nonce를, 카카오는 원문을 증명에 담는다.
        String expected = socialProvider == SocialProvider.APPLE ? Sha256.hex(nonce) : nonce;
        if (!expected.equals(jwt.getClaimAsString("nonce"))
                || !StringUtils.hasText(jwt.getSubject())
                || jwt.getExpiresAt() == null) {
            throw new BusinessException(AuthErrorCode.SOCIAL_TOKEN_INVALID);
        }
        return jwt.getSubject();
    }

    private Jwt decode(SocialProvider socialProvider, Provider provider, String idToken) {
        try {
            return provider.decoder().decode(idToken);
        } catch (BadJwtException e) {
            throw new BusinessException(AuthErrorCode.SOCIAL_TOKEN_INVALID);
        } catch (JwtException e) {
            log.warn("소셜 로그인 공개키를 받지 못했습니다: provider={}", socialProvider);
            throw new BusinessException(AuthErrorCode.SOCIAL_UNAVAILABLE);
        }
    }

    private static Provider provider(String clientId, String issuer, String keyUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withJwkSetUri(keyUrl)
                        .restOperations(new RestTemplate(requestFactory))
                        .build();
        decoder.setJwtValidator(
                JwtValidators.createDefaultWithValidators(
                        new JwtClaimValidator<Object>(
                                "iss", iss -> iss != null && issuer.equals(iss.toString())),
                        new JwtClaimValidator<List<String>>(
                                "aud", aud -> aud != null && aud.contains(clientId))));
        return new Provider(clientId, decoder);
    }

    private record Provider(String clientId, NimbusJwtDecoder decoder) {}
}
