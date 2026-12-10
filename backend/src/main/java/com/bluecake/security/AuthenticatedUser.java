package com.bluecake.security;

import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Spring Security {@link UserDetails} principal representing an authenticated BlueCake user.
 */
public class AuthenticatedUser implements UserDetails {

    private final Long id;
    private final String email;
    private final String password;
    private final Role role;
    private final Collection<GrantedAuthority> authorities;

    public AuthenticatedUser(Long id, String email, String password, Role role) {
        if (id == null) {
            throw new IllegalArgumentException("Authenticated user id must not be null");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Authenticated user email must not be blank");
        }
        if (role == null) {
            throw new IllegalArgumentException("Authenticated user role must not be null");
        }

        this.id = id;
        this.email = email.trim();
        this.password = password != null ? password : "";
        this.role = role;
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    public static AuthenticatedUser from(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User must not be null");
        }
        return new AuthenticatedUser(
                user.getId(),
                user.getEmail(),
                user.getPassword(),
                user.getRole()
        );
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String toString() {
        return "AuthenticatedUser{id=" + id + ", email='" + email + "', role=" + role + "}";
    }
}
