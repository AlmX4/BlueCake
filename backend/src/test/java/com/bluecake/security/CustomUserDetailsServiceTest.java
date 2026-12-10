package com.bluecake.security;

import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    private CustomUserDetailsService customUserDetailsService;

    @BeforeEach
    void setUp() {
        customUserDetailsService = new CustomUserDetailsService(userRepository);
    }

    @Test
    void shouldNormalizeEmailAndLoadClientAuthenticatedUser() {
        User client = buildUser(10L, "laura@example.com", "$2a$10$secretHashValue", Role.CLIENT);
        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(client));

        AuthenticatedUser result = customUserDetailsService.loadUserByUsername("  LAURA@Example.COM  ");

        verify(userRepository).findByEmail("laura@example.com");
        assertEquals(10L, result.getId());
        assertEquals("laura@example.com", result.getEmail());
        assertEquals("laura@example.com", result.getUsername());
        assertEquals("$2a$10$secretHashValue", result.getPassword());
        assertEquals(Role.CLIENT, result.getRole());
        assertEquals(1, result.getAuthorities().size());
        assertTrue(result.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_CLIENT".equals(authority.getAuthority())));
        assertTrue(result.isAccountNonExpired());
        assertTrue(result.isAccountNonLocked());
        assertTrue(result.isCredentialsNonExpired());
        assertTrue(result.isEnabled());
        assertFalse(result.toString().contains("secretHashValue"));
    }

    @Test
    void shouldLoadAdminAuthenticatedUserWithRoleAdminAuthority() {
        User admin = buildUser(1L, "admin@bluecake.local", "$2a$10$adminHash", Role.ADMIN);
        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(admin));

        AuthenticatedUser result = customUserDetailsService.loadUserByUsername("admin@bluecake.local");

        assertEquals(1L, result.getId());
        assertEquals(Role.ADMIN, result.getRole());
        assertTrue(result.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())));
        assertFalse(result.toString().contains("adminHash"));
    }

    @Test
    void shouldRejectNullAndBlankUsernameWithoutQueryingRepository() {
        assertThrows(UsernameNotFoundException.class, () -> customUserDetailsService.loadUserByUsername(null));
        assertThrows(UsernameNotFoundException.class, () -> customUserDetailsService.loadUserByUsername(""));
        assertThrows(UsernameNotFoundException.class, () -> customUserDetailsService.loadUserByUsername("   "));
        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldThrowUsernameNotFoundExceptionWhenUserDoesNotExist() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        UsernameNotFoundException ex = assertThrows(
                UsernameNotFoundException.class,
                () -> customUserDetailsService.loadUserByUsername("missing@example.com")
        );
        assertEquals("User not found", ex.getMessage());
    }

    @Test
    void shouldValidateRequiredFieldsInAuthenticatedUser() {
        assertThrows(IllegalArgumentException.class, () -> AuthenticatedUser.from(null));
        assertThrows(IllegalArgumentException.class,
                () -> new AuthenticatedUser(null, "laura@example.com", "hash", Role.CLIENT));
        assertThrows(IllegalArgumentException.class,
                () -> new AuthenticatedUser(1L, "   ", "hash", Role.CLIENT));
        assertThrows(IllegalArgumentException.class,
                () -> new AuthenticatedUser(1L, "laura@example.com", "hash", null));
    }

    private User buildUser(Long id, String email, String password, Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setEmail(email);
        user.setPassword(password);
        user.setRole(role);
        return user;
    }
}
