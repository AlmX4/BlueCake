package com.bluecake.security;

import com.bluecake.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CurrentUserProviderTest {

    private CurrentUserProvider currentUserProvider;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        currentUserProvider = new CurrentUserProvider();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldThrowAuthenticationExceptionWhenUnauthenticatedOrInvalidPrincipal() {
        AuthenticationCredentialsNotFoundException ex = assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> currentUserProvider.getCurrentUser()
        );
        assertEquals("Authentication is required or token is invalid", ex.getMessage());
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> currentUserProvider.getCurrentUserId());
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> currentUserProvider.getCurrentUserRole());
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> currentUserProvider.isAdmin());
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> currentUserProvider.assertOwner(10L));
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> currentUserProvider.assertOwnerOrAdmin(10L));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymousUser", null, List.of())
        );
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> currentUserProvider.getCurrentUser());
    }

    @Test
    void shouldResolveAuthenticatedClientAndEnforceOwnership() {
        AuthenticatedUser client = new AuthenticatedUser(10L, "laura@example.com", "hash", Role.CLIENT);
        setAuthenticatedUser(client);

        assertSame(client, currentUserProvider.getCurrentUser());
        assertEquals(10L, currentUserProvider.getCurrentUserId());
        assertEquals(Role.CLIENT, currentUserProvider.getCurrentUserRole());
        assertFalse(currentUserProvider.isAdmin());

        assertDoesNotThrow(() -> currentUserProvider.assertOwner(10L));
        assertDoesNotThrow(() -> currentUserProvider.assertOwnerOrAdmin(10L));

        AccessDeniedException otherOwnerEx = assertThrows(
                AccessDeniedException.class,
                () -> currentUserProvider.assertOwner(20L)
        );
        assertEquals("Access denied: insufficient permissions", otherOwnerEx.getMessage());

        assertThrows(AccessDeniedException.class, () -> currentUserProvider.assertOwner(null));
        assertThrows(AccessDeniedException.class, () -> currentUserProvider.assertOwnerOrAdmin(20L));
        assertThrows(AccessDeniedException.class, () -> currentUserProvider.assertOwnerOrAdmin(null));
    }

    @Test
    void shouldResolveAuthenticatedAdminAndAllowOwnerOrAdminBypass() {
        AuthenticatedUser admin = new AuthenticatedUser(1L, "admin@bluecake.local", "hash", Role.ADMIN);
        setAuthenticatedUser(admin);

        assertSame(admin, currentUserProvider.getCurrentUser());
        assertEquals(1L, currentUserProvider.getCurrentUserId());
        assertEquals(Role.ADMIN, currentUserProvider.getCurrentUserRole());
        assertTrue(currentUserProvider.isAdmin());

        assertDoesNotThrow(() -> currentUserProvider.assertOwner(1L));
        assertThrows(AccessDeniedException.class, () -> currentUserProvider.assertOwner(10L));
        assertDoesNotThrow(() -> currentUserProvider.assertOwnerOrAdmin(1L));
        assertDoesNotThrow(() -> currentUserProvider.assertOwnerOrAdmin(10L));
        assertDoesNotThrow(() -> currentUserProvider.assertOwnerOrAdmin(null));
    }

    private void setAuthenticatedUser(AuthenticatedUser user) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                user,
                null,
                user.getAuthorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
