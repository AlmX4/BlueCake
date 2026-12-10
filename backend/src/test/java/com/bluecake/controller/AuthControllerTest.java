package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.auth.LoginRequestDTO;
import com.bluecake.dto.auth.LoginResponseDTO;
import com.bluecake.dto.auth.RegisterRequestDTO;
import com.bluecake.dto.user.UserResponseDTO;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldRegisterCustomerWithoutAuthenticationAndReturn201WithoutPassword() throws Exception {
        RegisterRequestDTO request = buildValidRequest();
        UserResponseDTO createdUser = new UserResponseDTO(
                1L,
                "Laura",
                "Torres",
                "laura@example.com",
                "3001234567",
                Role.CLIENT
        );

        when(authService.register(any(RegisterRequestDTO.class))).thenReturn(createdUser);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.firstName").value("Laura"))
                .andExpect(jsonPath("$.lastName").value("Torres"))
                .andExpect(jsonPath("$.email").value("laura@example.com"))
                .andExpect(jsonPath("$.phone").value("3001234567"))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldReturn400ErrorResponseWhenBeanValidationFails() throws Exception {
        RegisterRequestDTO invalidRequest = new RegisterRequestDTO();
        invalidRequest.setFirstName("");
        invalidRequest.setLastName("Torres");
        invalidRequest.setEmail("not-an-email");
        invalidRequest.setPassword("");
        invalidRequest.setPhone("3001234567");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verify(authService, never()).register(any(RegisterRequestDTO.class));
    }

    @Test
    void shouldReturn400ErrorResponseWhenServiceThrowsBadRequestException() throws Exception {
        RegisterRequestDTO request = buildValidRequest();
        request.setPassword("short");

        when(authService.register(any(RegisterRequestDTO.class)))
                .thenThrow(new BadRequestException("Password must be at least 8 characters long"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Password must be at least 8 characters long"));
    }

    @Test
    void shouldReturn409ErrorResponseWhenEmailIsAlreadyRegistered() throws Exception {
        RegisterRequestDTO request = buildValidRequest();

        when(authService.register(any(RegisterRequestDTO.class)))
                .thenThrow(new ConflictException("Email is already registered"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email is already registered"));
    }

    @Test
    void shouldReturn400ErrorResponseWhenRequestBodyIsMalformed() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body"));

        verify(authService, never()).register(any(RegisterRequestDTO.class));
    }

    @Test
    void shouldLoginWithoutAuthenticationAndReturn200WithTokenAndPublicUser() throws Exception {
        LoginRequestDTO request = buildValidLoginRequest();
        UserResponseDTO user = new UserResponseDTO(
                1L,
                "Laura",
                "Torres",
                "laura@example.com",
                "3001234567",
                Role.CLIENT
        );
        LoginResponseDTO response = new LoginResponseDTO("signed.jwt.token", user);

        when(authService.login(any(LoginRequestDTO.class))).thenReturn(response);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signed.jwt.token"))
                .andExpect(jsonPath("$.user.id").value(1))
                .andExpect(jsonPath("$.user.firstName").value("Laura"))
                .andExpect(jsonPath("$.user.lastName").value("Torres"))
                .andExpect(jsonPath("$.user.email").value("laura@example.com"))
                .andExpect(jsonPath("$.user.phone").value("3001234567"))
                .andExpect(jsonPath("$.user.role").value("CLIENT"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldAcceptAdminBluecakeLocalEmailOnLogin() throws Exception {
        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail("admin@bluecake.local");
        request.setPassword("Admin1234");

        UserResponseDTO admin = new UserResponseDTO(
                1L,
                "Admin",
                "BlueCake",
                "admin@bluecake.local",
                "3000000000",
                Role.ADMIN
        );
        LoginResponseDTO response = new LoginResponseDTO("admin.jwt.token", admin);

        when(authService.login(any(LoginRequestDTO.class))).thenReturn(response);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("admin.jwt.token"))
                .andExpect(jsonPath("$.user.email").value("admin@bluecake.local"))
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.password").doesNotExist());
    }

    @Test
    void shouldReturn400WhenLoginBeanValidationFails() throws Exception {
        LoginRequestDTO invalidRequest = new LoginRequestDTO();
        invalidRequest.setEmail("not-an-email");
        invalidRequest.setPassword("");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verify(authService, never()).login(any(LoginRequestDTO.class));
    }

    @Test
    void shouldReturn400WhenLoginRequestBodyIsMalformed() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body"));

        verify(authService, never()).login(any(LoginRequestDTO.class));
    }

    @Test
    void shouldReturn401ErrorResponseWhenLoginCredentialsAreInvalid() throws Exception {
        LoginRequestDTO request = buildValidLoginRequest();

        when(authService.login(any(LoginRequestDTO.class)))
                .thenThrow(new BadCredentialsException("Invalid email or password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    private LoginRequestDTO buildValidLoginRequest() {
        LoginRequestDTO dto = new LoginRequestDTO();
        dto.setEmail("laura@example.com");
        dto.setPassword("Ejemplo123");
        return dto;
    }

    private RegisterRequestDTO buildValidRequest() {
        RegisterRequestDTO dto = new RegisterRequestDTO();
        dto.setFirstName("Laura");
        dto.setLastName("Torres");
        dto.setEmail("laura@example.com");
        dto.setPassword("Ejemplo123");
        dto.setPhone("3001234567");
        return dto;
    }
}
