package com.bluecake.security;

import com.bluecake.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Stateless filter that authenticates incoming HTTP requests carrying a valid Bearer JWT.
 * Invalid or mismatched tokens clear the security context and let Spring Security enforce
 * route-level access rules so public routes remain accessible and protected routes return 401.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String CLAIM_USER_ID = "userId";
    private static final String CLAIM_ROLE = "role";

    private final JwtService jwtService;
    private final CustomUserDetailsService customUserDetailsService;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            CustomUserDetailsService customUserDetailsService) {
        this.jwtService = jwtService;
        this.customUserDetailsService = customUserDetailsService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader(AUTHORIZATION_HEADER);
        if (authHeader == null
                || authHeader.length() < BEARER_PREFIX.length()
                || !authHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawToken = authHeader.substring(BEARER_PREFIX.length());
        if (rawToken.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = rawToken.trim();
        try {
            Claims claims = jwtService.parseClaims(token);
            String email = claims.getSubject();
            Number userIdClaim = claims.get(CLAIM_USER_ID, Number.class);
            String roleClaim = claims.get(CLAIM_ROLE, String.class);

            if (email == null || email.isBlank()
                    || userIdClaim == null
                    || !(userIdClaim instanceof Integer || userIdClaim instanceof Long)
                    || roleClaim == null || roleClaim.isBlank()
                    || claims.getExpiration() == null) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            Role tokenRole = Role.valueOf(roleClaim);
            Long userId = userIdClaim.longValue();

            AuthenticatedUser authenticatedUser = customUserDetailsService.loadUserByUsername(email);
            if (authenticatedUser != null
                    && authenticatedUser.getId().equals(userId)
                    && authenticatedUser.getEmail().equalsIgnoreCase(email.trim())
                    && authenticatedUser.getRole() == tokenRole) {
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        authenticatedUser,
                        null,
                        authenticatedUser.getAuthorities()
                );
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else {
                SecurityContextHolder.clearContext();
            }
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
