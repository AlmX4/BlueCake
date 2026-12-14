package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.user.UpdateProfileRequestDTO;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        CustomUserDetailsService.class,
        CurrentUserProvider.class,
        UserService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class UserControllerTest {

    private static final String AUTH_REQUIRED_MSG = "Authentication is required or token is invalid";
    private static final String ACCESS_DENIED_MSG = "Access denied: insufficient permissions";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @MockitoBean
    private UserRepository userRepository;

    private User clientUser;
    private User adminUser;
    private String clientToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        clientUser = buildUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$originalClientPasswordHash",
                "3001234567",
                Role.CLIENT
        );
        adminUser = buildUser(
                1L,
                "Admin",
                "BlueCake",
                "admin@bluecake.local",
                "$2a$10$originalAdminPasswordHash",
                "3000000000",
                Role.ADMIN
        );

        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(clientUser));
        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(10L)).thenReturn(Optional.of(clientUser));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        clientToken = jwtService.generateToken(clientUser);
        adminToken = jwtService.generateToken(adminUser);
    }

    @Test
    void shouldGetProfileForAuthenticatedClientWithoutPasswordInJson() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.firstName").value("Laura"))
                .andExpect(jsonPath("$.lastName").value("Torres"))
                .andExpect(jsonPath("$.email").value("laura@example.com"))
                .andExpect(jsonPath("$.phone").value("3001234567"))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldGetProfileForAuthenticatedAdminWithoutPasswordInJson() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.firstName").value("Admin"))
                .andExpect(jsonPath("$.lastName").value("BlueCake"))
                .andExpect(jsonPath("$.email").value("admin@bluecake.local"))
                .andExpect(jsonPath("$.phone").value("3000000000"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldReturn401OnGetProfileForMissingInvalidExpiredAndWithoutExpTokens() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String expiredToken = buildExpiredToken("laura@example.com", 10L, Role.CLIENT.name());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String tokenWithoutExp = buildTokenWithoutExpiration("laura@example.com", 10L, Role.CLIENT.name());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + tokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));
    }

    @Test
    void shouldAcceptLowercaseBearerPrefixOnGetProfile() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.email").value("laura@example.com"))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldReturn404WhenAuthenticatedUserIsMissingDuringServiceLookup() throws Exception {
        when(userRepository.findById(10L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("User not found"));
    }

    @Test
    void shouldUpdateProfileSuccessfullyWithStrictContractValues() throws Exception {
        UpdateProfileRequestDTO request = new UpdateProfileRequestDTO();
        request.setFirstName("Dr. Ana");
        request.setLastName("Torres 2");
        request.setEmail("user@localhost");
        request.setPhone("(607) 555-123");

        when(userRepository.existsByEmailAndIdNot("user@localhost", 10L)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.firstName").value("Dr. Ana"))
                .andExpect(jsonPath("$.lastName").value("Torres 2"))
                .andExpect(jsonPath("$.email").value("user@localhost"))
                .andExpect(jsonPath("$.phone").value("(607) 555-123"))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldReturn400WhenPutProfileBeanValidationFails() throws Exception {
        UpdateProfileRequestDTO invalidRequest = new UpdateProfileRequestDTO();
        invalidRequest.setFirstName("");
        invalidRequest.setLastName("a".repeat(61));
        invalidRequest.setEmail("not-an-email");
        invalidRequest.setPhone("1".repeat(21));

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldReturn400WhenPutProfileBodyIsMalformedJson() throws Exception {
        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body"));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldReturn401WhenPutProfileIsUnauthenticated() throws Exception {
        UpdateProfileRequestDTO request = buildValidUpdateRequest();

        mockMvc.perform(put("/api/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldReturn409WhenPutProfileEmailAlreadyExists() throws Exception {
        UpdateProfileRequestDTO request = buildValidUpdateRequest();
        request.setEmail("existing@example.com");

        when(userRepository.existsByEmailAndIdNot("existing@example.com", 10L)).thenReturn(true);

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email is already registered"));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldIgnoreAdversarialIdRoleAndPasswordFieldsInPutProfilePayload() throws Exception {
        String adversarialPayload = """
                {
                  "id": 1,
                  "role": "ADMIN",
                  "password": "HackedPassword123",
                  "firstName": "Laura",
                  "lastName": "Torres",
                  "email": "laura@example.com",
                  "phone": "3009998888"
                }
                """;

        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adversarialPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.firstName").value("Laura"))
                .andExpect(jsonPath("$.lastName").value("Torres"))
                .andExpect(jsonPath("$.email").value("laura@example.com"))
                .andExpect(jsonPath("$.phone").value("3009998888"))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());

        assertEquals(10L, clientUser.getId());
        assertEquals(Role.CLIENT, clientUser.getRole());
        assertEquals("$2a$10$originalClientPasswordHash", clientUser.getPassword());
    }

    @Test
    void shouldInvalidatePreviousJwtAfterEmailChangeInPutProfile() throws Exception {
        AtomicReference<User> persistedUser = new AtomicReference<>(clientUser);

        when(userRepository.findByEmail(anyString())).thenAnswer(invocation -> {
            String email = invocation.getArgument(0);
            User current = persistedUser.get();
            return current.getEmail().equalsIgnoreCase(email) ? Optional.of(current) : Optional.empty();
        });
        when(userRepository.findById(10L)).thenAnswer(invocation -> Optional.of(persistedUser.get()));
        when(userRepository.existsByEmailAndIdNot("laura.nueva@example.com", 10L)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User updated = invocation.getArgument(0);
            persistedUser.set(updated);
            return updated;
        });

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("laura@example.com"));

        UpdateProfileRequestDTO request = new UpdateProfileRequestDTO();
        request.setFirstName("Laura");
        request.setLastName("Torres");
        request.setEmail("Laura.Nueva@Example.COM");
        request.setPhone("3001234567");

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("laura.nueva@example.com"));

        // Previous JWT carries old email subject, so JwtAuthenticationFilter rejects it with 401.
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        // A freshly minted JWT with the updated email authenticates normally.
        String newToken = jwtService.generateToken(persistedUser.get());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.email").value("laura.nueva@example.com"))
                .andExpect(jsonPath("$.role").value("CLIENT"));
    }

    @Test
    void shouldListRegisteredClientsForAuthenticatedAdminWithoutSensitiveFields() throws Exception {
        User secondClient = buildUser(
                12L,
                "Carlos",
                "Ruiz",
                "carlos@example.com",
                "$2a$10$secondClientPasswordHash",
                "3015556677",
                Role.CLIENT
        );

        when(userRepository.findByRoleOrderByIdAsc(Role.CLIENT))
                .thenReturn(List.of(clientUser, secondClient));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].firstName").value("Laura"))
                .andExpect(jsonPath("$[0].lastName").value("Torres"))
                .andExpect(jsonPath("$[0].email").value("laura@example.com"))
                .andExpect(jsonPath("$[0].phone").value("3001234567"))
                .andExpect(jsonPath("$[0].role").value("CLIENT"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$[0].hash").doesNotExist())
                .andExpect(jsonPath("$[0].token").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(12))
                .andExpect(jsonPath("$[1].firstName").value("Carlos"))
                .andExpect(jsonPath("$[1].lastName").value("Ruiz"))
                .andExpect(jsonPath("$[1].email").value("carlos@example.com"))
                .andExpect(jsonPath("$[1].phone").value("3015556677"))
                .andExpect(jsonPath("$[1].role").value("CLIENT"))
                .andExpect(jsonPath("$[1].password").doesNotExist())
                .andExpect(jsonPath("$[1].passwordHash").doesNotExist())
                .andExpect(jsonPath("$[1].hash").doesNotExist())
                .andExpect(jsonPath("$[1].token").doesNotExist())
                .andExpect(content().string(not(containsString("$2a$10$"))))
                .andExpect(content().string(not(containsString("ADMIN"))));

        verify(userRepository).findByRoleOrderByIdAsc(Role.CLIENT);
        verify(userRepository, never()).findByRoleOrderByIdAsc(Role.ADMIN);
    }

    @Test
    void shouldReturnEmptyArrayForAuthenticatedAdminWhenNoClientsExist() throws Exception {
        when(userRepository.findByRoleOrderByIdAsc(Role.CLIENT)).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));

        verify(userRepository).findByRoleOrderByIdAsc(Role.CLIENT);
    }

    @Test
    void shouldAcceptLowercaseBearerPrefixOnAdminUsersEndpoint() throws Exception {
        when(userRepository.findByRoleOrderByIdAsc(Role.CLIENT)).thenReturn(List.of(clientUser));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].email").value("laura@example.com"))
                .andExpect(jsonPath("$[0].role").value("CLIENT"))
                .andExpect(jsonPath("$[0].password").doesNotExist());
    }

    @Test
    void shouldReturn403WhenAuthenticatedClientRequestsAdminUsers() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        verify(userRepository, never()).findByRoleOrderByIdAsc(any());
    }

    @Test
    void shouldReturn401OnAdminUsersForMissingMalformedExpiredAndWithoutExpTokens() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String expiredAdminToken = buildExpiredToken("admin@bluecake.local", 1L, Role.ADMIN.name());
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + expiredAdminToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String adminTokenWithoutExp = buildTokenWithoutExpiration("admin@bluecake.local", 1L, Role.ADMIN.name());
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminTokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        verify(userRepository, never()).findByRoleOrderByIdAsc(any());
    }

    private UpdateProfileRequestDTO buildValidUpdateRequest() {
        UpdateProfileRequestDTO dto = new UpdateProfileRequestDTO();
        dto.setFirstName("Laura");
        dto.setLastName("Torres");
        dto.setEmail("laura@example.com");
        dto.setPhone("3001234567");
        return dto;
    }

    private String buildExpiredToken(String email, Long userId, String role) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    private String buildTokenWithoutExpiration(String email, Long userId, String role) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(new Date())
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    private User buildUser(
            Long id,
            String firstName,
            String lastName,
            String email,
            String hashedPassword,
            String phone,
            Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPassword(hashedPassword);
        user.setPhone(phone);
        user.setRole(role);
        return user;
    }
}
