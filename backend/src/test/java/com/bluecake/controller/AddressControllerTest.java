package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.address.AddressRequestDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.repository.AddressRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.*;
import com.bluecake.service.AddressService;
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

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AddressController.class)
@Import({
        SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class,
        CustomUserDetailsService.class, CurrentUserProvider.class, AddressService.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, GlobalExceptionHandler.class
})
class AddressControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Value("${app.jwt.secret}") private String jwtSecret;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private AddressRepository addressRepository;

    private User client;
    private User otherClient;
    private String clientToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        client = user(10L, "laura@example.com", Role.CLIENT);
        otherClient = user(20L, "carlos@example.com", Role.CLIENT);
        User admin = user(1L, "admin@bluecake.local", Role.ADMIN);
        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(client));
        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(admin));
        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        clientToken = jwtService.generateToken(client);
        adminToken = jwtService.generateToken(admin);
    }

    @Test
    void shouldSupportFullCrudLowercaseBearerSymbolsMaxLengthsAndBlankReference() throws Exception {
        Address stored = address(5L, client, "Calle 10 # 3-25", "Centro", "Cúcuta", "Casa blanca");
        when(addressRepository.findByUserIdOrderByIdAsc(10L)).thenReturn(List.of(stored));
        when(addressRepository.findById(5L)).thenReturn(Optional.of(stored));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(inv -> {
            Address a = inv.getArgument(0);
            if (a.getId() == null) ReflectionTestUtils.setField(a, "id", 11L);
            return a;
        });

        mockMvc.perform(get("/api/addresses").header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].city").value("Cúcuta"))
                .andExpect(jsonPath("$[0].user").doesNotExist())
                .andExpect(jsonPath("$[0].userId").doesNotExist());

        mockMvc.perform(get("/api/addresses/5").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reference").value("Casa blanca"));

        AddressRequestDTO maxSymbols = new AddressRequestDTO("C".repeat(190) + " #1-2/3(Ñ)", "B".repeat(100), "R".repeat(255));
        mockMvc.perform(post("/api/addresses").header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(maxSymbols)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.streetAddress").value(maxSymbols.streetAddress()));

        AddressRequestDTO update = new AddressRequestDTO("Av. 0 # 20-10", "La Riviera", "   ");
        mockMvc.perform(put("/api/addresses/5").header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value(nullValue()));

        mockMvc.perform(delete("/api/addresses/5").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(addressRepository).delete(stored);
        verify(addressRepository).flush();
    }

    @Test
    void shouldIgnoreAdversarialCityUserIdAndIdFieldsOnCreateAndUpdate() throws Exception {
        String payload = """
                {"id":999,"userId":999,"city":"Bogotá","streetAddress":"Calle 10 # 3-25","neighborhood":"Centro","reference":null}
                """;
        Address owned = address(5L, client, "Old", "Old", "Cúcuta", null);
        when(addressRepository.findById(5L)).thenReturn(Optional.of(owned));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(inv -> {
            Address a = inv.getArgument(0);
            if (a.getId() == null) ReflectionTestUtils.setField(a, "id", 21L);
            return a;
        });

        mockMvc.perform(post("/api/addresses").header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(21))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.userId").doesNotExist());

        mockMvc.perform(put("/api/addresses/5").header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.city").value("Cúcuta"));
        assertSame(client, owned.getUser());
    }

    @Test
    void shouldEnforceOwnership403AndNotFound404() throws Exception {
        Address otherAddress = address(8L, otherClient, "Av. Libertadores", "Niza", "Cúcuta", null);
        when(addressRepository.findById(8L)).thenReturn(Optional.of(otherAddress));
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());
        String validJson = objectMapper.writeValueAsString(new AddressRequestDTO("Calle 1", "Centro", null));

        mockMvc.perform(get("/api/addresses/8").header("Authorization", "Bearer " + clientToken)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/addresses/8").header("Authorization", "Bearer " + clientToken)
                .contentType(MediaType.APPLICATION_JSON).content(validJson)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/addresses/8").header("Authorization", "Bearer " + clientToken)).andExpect(status().isForbidden());

        mockMvc.perform(get("/api/addresses/999").header("Authorization", "Bearer " + clientToken)).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/addresses/999").header("Authorization", "Bearer " + clientToken)
                .contentType(MediaType.APPLICATION_JSON).content(validJson)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/addresses/999").header("Authorization", "Bearer " + clientToken)).andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn400ForInvalidIdsValidationErrorsAndMalformedJson() throws Exception {
        String validJson = objectMapper.writeValueAsString(new AddressRequestDTO("Calle 1", "Centro", null));
        String invalidJson = objectMapper.writeValueAsString(new AddressRequestDTO("", "b".repeat(101), "r".repeat(256)));

        mockMvc.perform(get("/api/addresses/0").header("Authorization", "Bearer " + clientToken)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/addresses/-1").header("Authorization", "Bearer " + clientToken)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/addresses/abc").header("Authorization", "Bearer " + clientToken)).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/addresses/0").header("Authorization", "Bearer " + clientToken)
                .contentType(MediaType.APPLICATION_JSON).content(validJson)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/addresses").header("Authorization", "Bearer " + clientToken)
                .contentType(MediaType.APPLICATION_JSON).content(invalidJson)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/addresses").header("Authorization", "Bearer " + clientToken)
                .contentType(MediaType.APPLICATION_JSON).content("{invalid")).andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn401ForInvalidJwtsAnd403ForAdminRole() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expired = Jwts.builder().subject("laura@example.com").claim("userId", 10L).claim("role", "CLIENT")
                .expiration(new Date(System.currentTimeMillis() - 60_000L)).signWith(key, Jwts.SIG.HS256).compact();
        String noExp = Jwts.builder().subject("laura@example.com").claim("userId", 10L).claim("role", "CLIENT")
                .issuedAt(new Date()).signWith(key, Jwts.SIG.HS256).compact();

        mockMvc.perform(get("/api/addresses")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/addresses").header("Authorization", "Bearer invalid.jwt")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/addresses").header("Authorization", "Bearer " + expired)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/addresses").header("Authorization", "Bearer " + noExp)).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/addresses").header("Authorization", "Bearer " + adminToken)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/addresses").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"streetAddress\":\"A\",\"neighborhood\":\"B\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/addresses/5").header("Authorization", "Bearer " + adminToken)).andExpect(status().isForbidden());
    }

    private User user(Long id, String email, Role role) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setEmail(email);
        u.setPassword("$2a$10$hash");
        u.setRole(role);
        return u;
    }

    private Address address(Long id, User user, String street, String neighborhood, String city, String ref) {
        Address a = new Address();
        ReflectionTestUtils.setField(a, "id", id);
        a.setUser(user);
        a.setStreetAddress(street);
        a.setNeighborhood(neighborhood);
        a.setCity(city);
        a.setReference(ref);
        return a;
    }
}
