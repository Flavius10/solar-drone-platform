package com.solar.backend.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234567890";
    private JwtUtil jwt;

    @BeforeEach
    void setUp() {
        jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "secret", SECRET);
        ReflectionTestUtils.setField(jwt, "expirationMs", 60_000L);
    }

    @Test
    void roundTripKeepsClaims() {
        String token = jwt.generateToken("flavius", "ADMIN", "PRO");
        assertEquals("flavius", jwt.extractUsername(token));
        assertEquals("ADMIN", jwt.extractRole(token));
        assertEquals("PRO", jwt.extractSubscriptionTier(token));
        assertTrue(jwt.isTokenValid(token, "flavius"));
    }

    @Test
    void tokenIsNotValidForAnotherUser() {
        String token = jwt.generateToken("flavius", "ADMIN", "PRO");
        assertFalse(jwt.isTokenValid(token, "someone-else"));
    }

    @Test
    void expiredTokenIsRejected() {
        ReflectionTestUtils.setField(jwt, "expirationMs", -1000L);
        String token = jwt.generateToken("flavius", "ADMIN", "PRO");
        assertThrows(JwtException.class, () -> jwt.isTokenValid(token, "flavius"));
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwt.generateToken("flavius", "ADMIN", "PRO");
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("AAA") ? "BBB" : "AAA");
        assertThrows(JwtException.class, () -> jwt.extractUsername(tampered));
    }

    @Test
    void tokenSignedWithOtherSecretIsRejected() {
        JwtUtil other = new JwtUtil();
        ReflectionTestUtils.setField(other, "secret", "another-secret-another-secret-0987654321");
        ReflectionTestUtils.setField(other, "expirationMs", 60_000L);
        String foreign = other.generateToken("flavius", "ADMIN", "PRO");
        assertThrows(JwtException.class, () -> jwt.extractUsername(foreign));
    }
}
