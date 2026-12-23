package com.aiguidedpractice.backend.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(String jwtSecret, String issuer, Duration accessTokenTtl,
                             Duration refreshTokenTtl, boolean cookieSecure,
                             String googleClientId) {
}
