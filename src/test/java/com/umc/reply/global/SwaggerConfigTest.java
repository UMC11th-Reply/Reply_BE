package com.umc.reply.global;

import static org.assertj.core.api.Assertions.assertThat;

import com.umc.reply.global.swagger.SwaggerConfig;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

class SwaggerConfigTest {
    @Test
    void bearerAuthIsRegisteredAndUsedByDefault() {
        var api = new SwaggerConfig().openApi();
        var scheme = api.getComponents().getSecuritySchemes().get("bearerAuth");

        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
        assertThat(scheme.getScheme()).isEqualTo("bearer");
        assertThat(scheme.getDescription()).contains("접두어 없이");
        assertThat(api.getSecurity())
                .anySatisfy(item -> assertThat(item).containsKey("bearerAuth"));
    }
}
