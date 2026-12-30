package com.umc.reply.global.security;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** accessToken을 만든다. 소셜 로그인과 개발용 토큰이 함께 쓴다. */
@Component
@RequiredArgsConstructor
public class AccessTokenProvider {

    private static final Duration VALIDITY = Duration.ofHours(1);

    private final JwtEncoder jwtEncoder;

    public String create(long memberId) {
        Instant now = Instant.now();
        JwtClaimsSet claims =
                JwtClaimsSet.builder()
                        .subject(String.valueOf(memberId))
                        .issuedAt(now)
                        .expiresAt(now.plus(VALIDITY))
                        .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
