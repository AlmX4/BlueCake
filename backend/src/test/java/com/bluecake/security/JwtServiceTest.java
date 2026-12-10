package com.bluecake.security;

import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String VALID_SECRET = "bluecake-unit-test-jwt-secret-key-at-least-32-bytes";
    private static final String OTHER_SECRET = "another-different-jwt-secret-key-at-least-32-bytes";
    private static final long EXPIRATION_MS = 3_600_000L;

    @Test
    void shouldGenerateAndParseValidTokenForClientAndAdmin() {
        JwtService jwtService = new JwtService(VALID_SECRET, EXPIRATION_MS);

        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String clientToken = jwtService.generateToken(client);

        assertNotNull(clientToken);
        assertTrue(jwtService.isTokenValid(clientToken));
        assertEquals("laura@example.com", jwtService.extractEmail(clientToken));
        assertEquals(10L, jwtService.extractUserId(clientToken));
        assertEquals("CLIENT", jwtService.extractRole(clientToken));

        Claims claims = jwtService.parseClaims(clientToken);
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getExpiration());
        assertEquals(EXPIRATION_MS, claims.getExpiration().getTime() - claims.getIssuedAt().getTime());

        User admin = buildUser(1L, "admin@bluecake.local", Role.ADMIN);
        String adminToken = jwtService.generateToken(admin);

        assertTrue(jwtService.isTokenValid(adminToken));
        assertEquals("admin@bluecake.local", jwtService.extractEmail(adminToken));
        assertEquals(1L, jwtService.extractUserId(adminToken));
        assertEquals("ADMIN", jwtService.extractRole(adminToken));
    }

    @Test
    void shouldFailFastWhenSecretIsNullBlankOrShorterThan32Utf8Bytes() {
        assertThrows(IllegalStateException.class, () -> new JwtService(null, EXPIRATION_MS));
        assertThrows(IllegalStateException.class, () -> new JwtService("   ", EXPIRATION_MS));

        String shortSecret = "too-short-secret-value-123";
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new JwtService(shortSecret, EXPIRATION_MS)
        );
        assertFalse(ex.getMessage().contains(shortSecret));
    }

    @Test
    void shouldFailFastWhenExpirationIsNotPositive() {
        assertThrows(IllegalStateException.class, () -> new JwtService(VALID_SECRET, 0L));
        assertThrows(IllegalStateException.class, () -> new JwtService(VALID_SECRET, -1000L));
    }

    @Test
    void shouldRejectNullOrIncompleteUserWhenGeneratingToken() {
        JwtService jwtService = new JwtService(VALID_SECRET, EXPIRATION_MS);

        assertThrows(IllegalArgumentException.class, () -> jwtService.generateToken(null));

        User missingId = new User();
        missingId.setEmail("laura@example.com");
        missingId.setRole(Role.CLIENT);
        assertThrows(IllegalArgumentException.class, () -> jwtService.generateToken(missingId));
    }

    @Test
    void shouldRejectTamperedWrongKeyMalformedAndBlankTokens() {
        JwtService jwtService = new JwtService(VALID_SECRET, EXPIRATION_MS);
        JwtService otherJwtService = new JwtService(OTHER_SECRET, EXPIRATION_MS);

        User user = buildUser(5L, "laura@example.com", Role.CLIENT);
        String validToken = jwtService.generateToken(user);

        String[] parts = validToken.split("\\.");
        char lastChar = parts[2].charAt(parts[2].length() - 1);
        char alteredChar = (lastChar == 'a') ? 'b' : 'a';
        String tamperedToken = parts[0] + "." + parts[1] + "."
                + parts[2].substring(0, parts[2].length() - 1) + alteredChar;

        String otherKeyToken = otherJwtService.generateToken(user);

        assertFalse(jwtService.isTokenValid(tamperedToken));
        assertFalse(jwtService.isTokenValid(otherKeyToken));
        assertFalse(jwtService.isTokenValid("not.a.jwt"));
        assertFalse(jwtService.isTokenValid(""));
        assertFalse(jwtService.isTokenValid("   "));
        assertFalse(jwtService.isTokenValid(null));

        assertThrows(JwtException.class, () -> jwtService.parseClaims(tamperedToken));
        assertThrows(JwtException.class, () -> jwtService.parseClaims(otherKeyToken));
        assertThrows(JwtException.class, () -> jwtService.parseClaims("not.a.jwt"));
        assertThrows(IllegalArgumentException.class, () -> jwtService.parseClaims("  "));
        assertThrows(IllegalArgumentException.class, () -> jwtService.parseClaims(null));
    }

    @Test
    void shouldRejectExpiredToken() {
        JwtService jwtService = new JwtService(VALID_SECRET, EXPIRATION_MS);
        SecretKey key = Keys.hmacShaKeyFor(VALID_SECRET.getBytes(StandardCharsets.UTF_8));

        Date pastIssuedAt = new Date(System.currentTimeMillis() - 120_000L);
        Date pastExpiration = new Date(System.currentTimeMillis() - 60_000L);

        String expiredToken = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", Role.CLIENT.name())
                .issuedAt(pastIssuedAt)
                .expiration(pastExpiration)
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertFalse(jwtService.isTokenValid(expiredToken));
        assertThrows(ExpiredJwtException.class, () -> jwtService.parseClaims(expiredToken));
    }

    @Test
    void shouldRejectSignedTokenWithoutExpirationClaim() {
        JwtService jwtService = new JwtService(VALID_SECRET, EXPIRATION_MS);
        SecretKey key = Keys.hmacShaKeyFor(VALID_SECRET.getBytes(StandardCharsets.UTF_8));

        String tokenWithoutExp = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", Role.CLIENT.name())
                .issuedAt(new Date())
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertFalse(jwtService.isTokenValid(tokenWithoutExp));
    }

    private User buildUser(Long id, String email, Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setEmail(email);
        user.setRole(role);
        return user;
    }
}
