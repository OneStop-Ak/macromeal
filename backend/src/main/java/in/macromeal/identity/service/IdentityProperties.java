package in.macromeal.identity.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("macromeal.identity")
public record IdentityProperties(
        String jwtSecret, Duration tokenTtl, Duration otpTtl,
        int otpMaxAttempts, int otpMaxPerWindow, Duration otpWindow,
        String bootstrapAdminPhone) {

    public IdentityProperties {
        if (jwtSecret == null || jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("macromeal.identity.jwt-secret must be at least 32 bytes");
        }
    }
}
