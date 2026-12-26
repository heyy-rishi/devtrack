package com.devtrack.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed binding for {@code devtrack.jwt.*} properties.
 */
@ConfigurationProperties(prefix = "devtrack.jwt")
public record JwtProperties(
        String secret,
        long expirationMs
) {
}
