package com.bluecake.security;

import com.bluecake.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Helper bean that resolves the authenticated user from {@link SecurityContextHolder}
 * and enforces resource ownership checks in service-layer operations (RN-006 / API-006).
 */
@Component
public class CurrentUserProvider {

    private static final String AUTH_REQUIRED_MESSAGE = "Authentication is required or token is invalid";
    private static final String ACCESS_DENIED_MESSAGE = "Access denied: insufficient permissions";

    public AuthenticatedUser getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUser authenticatedUser)) {
            throw new AuthenticationCredentialsNotFoundException(AUTH_REQUIRED_MESSAGE);
        }
        return authenticatedUser;
    }

    public Long getCurrentUserId() {
        return getCurrentUser().getId();
    }

    public Role getCurrentUserRole() {
        return getCurrentUser().getRole();
    }

    public boolean isAdmin() {
        return getCurrentUserRole() == Role.ADMIN;
    }

    public void assertOwner(Long resourceOwnerId) {
        Long currentUserId = getCurrentUserId();
        if (resourceOwnerId == null || !currentUserId.equals(resourceOwnerId)) {
            throw new AccessDeniedException(ACCESS_DENIED_MESSAGE);
        }
    }

    public void assertOwnerOrAdmin(Long resourceOwnerId) {
        if (isAdmin()) {
            return;
        }
        assertOwner(resourceOwnerId);
    }
}
