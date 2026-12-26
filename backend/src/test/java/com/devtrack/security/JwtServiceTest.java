package com.devtrack.security;

import com.devtrack.config.JwtProperties;
import com.devtrack.enums.GlobalRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "dGVzdC1vbmx5LWRldnRyYWNrLWp3dC1zZWNyZXQta2V5LWF0LWxlYXN0LTI1Ni1iaXRzLWxvbmc=";

    private final UserPrincipal principal = new UserPrincipal(
            42L,
            "Rishi Dangi",
            "rishi@devtrack.io",
            "bcrypt-hash",
            GlobalRole.USER,
            true,
            3
    );

    @Test
    void generatesAndParsesValidToken() {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 60_000L));

        String token = jwtService.generateToken(principal);
        Claims claims = jwtService.parseAndValidate(token);

        assertThat(jwtService.extractUserId(claims)).isEqualTo(42L);
        assertThat(jwtService.extractTokenVersion(claims)).isEqualTo(3);
        assertThat(claims.get("email", String.class)).isEqualTo("rishi@devtrack.io");
        assertThat(claims.get("role", String.class)).isEqualTo("USER");
        assertThat(jwtService.getExpirationSeconds()).isEqualTo(60L);
    }

    @Test
    void rejectsTamperedTokenSignature() {
        JwtService jwtService = new JwtService(new JwtProperties(TEST_SECRET, 60_000L));
        String token = jwtService.generateToken(principal);
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("aa") ? "bb" : "aa");

        assertThatThrownBy(() -> jwtService.parseAndValidate(tampered))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void rejectsExpiredToken() {
        JwtService expiredService = new JwtService(new JwtProperties(TEST_SECRET, -1_000L));
        String token = expiredService.generateToken(principal);

        assertThatThrownBy(() -> expiredService.parseAndValidate(token))
                .isInstanceOf(ExpiredJwtException.class);
    }
}
