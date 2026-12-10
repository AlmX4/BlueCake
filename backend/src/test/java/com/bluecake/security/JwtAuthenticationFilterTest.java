package com.bluecake.security;

import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final String TEST_SECRET = "bluecake-filter-test-jwt-secret-key-at-least-32-bytes";
    private static final long EXPIRATION_MS = 3_600_000L;

    private JwtService jwtService;

    @Mock
    private CustomUserDetailsService customUserDetailsService;

    @Mock
    private FilterChain filterChain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtService = new JwtService(TEST_SECRET, EXPIRATION_MS);
        filter = new JwtAuthenticationFilter(jwtService, customUserDetailsService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldContinueChainWhenAuthorizationHeaderIsMissingOrNotBearer() throws Exception {
        MockHttpServletRequest missingHeaderRequest = new MockHttpServletRequest();
        MockHttpServletResponse response1 = new MockHttpServletResponse();

        filter.doFilterInternal(missingHeaderRequest, response1, filterChain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(missingHeaderRequest, response1);

        MockHttpServletRequest basicAuthRequest = new MockHttpServletRequest();
        basicAuthRequest.addHeader("Authorization", "Basic dXNlcjpwYXNz");
        MockHttpServletResponse response2 = new MockHttpServletResponse();

        filter.doFilterInternal(basicAuthRequest, response2, filterChain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(basicAuthRequest, response2);

        MockHttpServletRequest blankBearerRequest = new MockHttpServletRequest();
        blankBearerRequest.addHeader("Authorization", "Bearer    ");
        MockHttpServletResponse response3 = new MockHttpServletResponse();

        filter.doFilterInternal(blankBearerRequest, response3, filterChain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(blankBearerRequest, response3);

        MockHttpServletRequest bearerNoSpaceRequest = new MockHttpServletRequest();
        bearerNoSpaceRequest.addHeader("Authorization", "BearerNoSpace");
        MockHttpServletResponse response4 = new MockHttpServletResponse();

        filter.doFilterInternal(bearerNoSpaceRequest, response4, filterChain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(bearerNoSpaceRequest, response4);

        verifyNoInteractions(customUserDetailsService);
    }

    @Test
    void shouldPreserveExistingAuthenticationInSecurityContext() throws Exception {
        AuthenticatedUser existingUser = new AuthenticatedUser(1L, "admin@bluecake.local", "hash", Role.ADMIN);
        Authentication existingAuth = new UsernamePasswordAuthenticationToken(
                existingUser, null, existingUser.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(existingAuth);

        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertSame(existingAuth, SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(customUserDetailsService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldAuthenticateValidBearerTokenAndSetPrincipal() throws Exception {
        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);
        AuthenticatedUser authenticatedUser = AuthenticatedUser.from(client);

        when(customUserDetailsService.loadUserByUsername("laura@example.com")).thenReturn(authenticatedUser);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        assertTrue(auth.isAuthenticated());
        AuthenticatedUser principal = assertInstanceOf(AuthenticatedUser.class, auth.getPrincipal());
        assertEquals(10L, principal.getId());
        assertEquals("laura@example.com", principal.getEmail());
        assertEquals(Role.CLIENT, principal.getRole());
        assertNull(auth.getCredentials());
        assertNotNull(auth.getDetails());
        assertTrue(auth.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_CLIENT".equals(authority.getAuthority())));
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenTokenIsExpiredOrMalformed() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        String expiredToken = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", Role.CLIENT.name())
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        MockHttpServletRequest expiredRequest = new MockHttpServletRequest();
        expiredRequest.addHeader("Authorization", "Bearer " + expiredToken);
        MockHttpServletResponse response1 = new MockHttpServletResponse();

        filter.doFilterInternal(expiredRequest, response1, filterChain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(200, response1.getStatus());
        verify(filterChain).doFilter(expiredRequest, response1);

        MockHttpServletRequest malformedRequest = new MockHttpServletRequest();
        malformedRequest.addHeader("Authorization", "Bearer malformed.jwt.token");
        MockHttpServletResponse response2 = new MockHttpServletResponse();

        filter.doFilterInternal(malformedRequest, response2, filterChain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(200, response2.getStatus());
        verify(filterChain).doFilter(malformedRequest, response2);

        verifyNoInteractions(customUserDetailsService);
    }

    @Test
    void shouldClearContextAndContinueWhenTokenHasInvalidRoleOrMissingClaims() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        String invalidRoleToken = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "SUPERADMIN")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + EXPIRATION_MS))
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + invalidRoleToken);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(customUserDetailsService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenUserIsNotFound() throws Exception {
        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);

        when(customUserDetailsService.loadUserByUsername("laura@example.com"))
                .thenThrow(new UsernameNotFoundException("User not found"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenUserIdDoesNotMatchPersistedUser() throws Exception {
        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);
        AuthenticatedUser differentIdUser = new AuthenticatedUser(99L, "laura@example.com", "hash", Role.CLIENT);

        when(customUserDetailsService.loadUserByUsername("laura@example.com")).thenReturn(differentIdUser);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenRoleDoesNotMatchPersistedUser() throws Exception {
        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);
        AuthenticatedUser differentRoleUser = new AuthenticatedUser(10L, "laura@example.com", "hash", Role.ADMIN);

        when(customUserDetailsService.loadUserByUsername("laura@example.com")).thenReturn(differentRoleUser);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenEmailDoesNotMatchPersistedUser() throws Exception {
        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);
        AuthenticatedUser differentEmailUser = new AuthenticatedUser(10L, "other@example.com", "hash", Role.CLIENT);

        when(customUserDetailsService.loadUserByUsername("laura@example.com")).thenReturn(differentEmailUser);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldClearContextAndContinueWhenSignedTokenHasNoExpirationClaim() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        String tokenWithoutExp = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", Role.CLIENT.name())
                .issuedAt(new Date())
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + tokenWithoutExp);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(customUserDetailsService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldAuthenticateSameJwtWithCaseInsensitiveBearerPrefixAndPreserveTokenCasing() throws Exception {
        JwtService jwtServiceSpy = spy(jwtService);
        JwtAuthenticationFilter spyFilter = new JwtAuthenticationFilter(jwtServiceSpy, customUserDetailsService);

        User client = buildUser(10L, "laura@example.com", Role.CLIENT);
        String token = jwtService.generateToken(client);
        AuthenticatedUser authenticatedUser = AuthenticatedUser.from(client);

        when(customUserDetailsService.loadUserByUsername("laura@example.com")).thenReturn(authenticatedUser);

        MockHttpServletRequest standardPrefixRequest = new MockHttpServletRequest();
        standardPrefixRequest.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response1 = new MockHttpServletResponse();

        spyFilter.doFilterInternal(standardPrefixRequest, response1, filterChain);

        Authentication auth1 = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth1);
        assertTrue(auth1.isAuthenticated());
        AuthenticatedUser principal1 = assertInstanceOf(AuthenticatedUser.class, auth1.getPrincipal());
        assertEquals(10L, principal1.getId());
        verify(filterChain).doFilter(standardPrefixRequest, response1);

        SecurityContextHolder.clearContext();

        MockHttpServletRequest lowercasePrefixRequest = new MockHttpServletRequest();
        lowercasePrefixRequest.addHeader("Authorization", "bearer " + token);
        MockHttpServletResponse response2 = new MockHttpServletResponse();

        spyFilter.doFilterInternal(lowercasePrefixRequest, response2, filterChain);

        Authentication auth2 = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth2);
        assertTrue(auth2.isAuthenticated());
        AuthenticatedUser principal2 = assertInstanceOf(AuthenticatedUser.class, auth2.getPrincipal());
        assertEquals(10L, principal2.getId());
        verify(filterChain).doFilter(lowercasePrefixRequest, response2);

        verify(jwtServiceSpy, times(2)).parseClaims(token);
    }

    private User buildUser(Long id, String email, Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setEmail(email);
        user.setPassword("$2a$10$encodedPasswordHash");
        user.setRole(role);
        return user;
    }
}
