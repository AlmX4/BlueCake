package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.address.AddressRequestDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.repository.AddressRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AddressController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        CustomUserDetailsService.class,
        CurrentUserProvider.class,
        AddressService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class AddressControllerTest {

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

    @MockitoBean
    private AddressRepository addressRepository;

    private User clientUser;
    private User otherClientUser;
    private User adminUser;
    private String clientToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        clientUser = buildUser(10L, "Laura", "Torres", "laura@example.com", Role.CLIENT);
        otherClientUser = buildUser(20L, "Carlos", "Díaz", "carlos@example.com", Role.CLIENT);
        adminUser = buildUser(1L, "Admin", "BlueCake", "admin@bluecake.local", Role.ADMIN);

        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(clientUser));
        when(userRepository.findByEmail("carlos@example.com")).thenReturn(Optional.of(otherClientUser));
        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(10L)).thenReturn(Optional.of(clientUser));
        when(userRepository.findById(20L)).thenReturn(Optional.of(otherClientUser));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        clientToken = jwtService.generateToken(clientUser);
        adminToken = jwtService.generateToken(adminUser);
    }

    @Test
    void shouldListClientAddressesWithoutExposingUserFields() throws Exception {
        Address first = buildAddress(1L, clientUser, "Calle 10 # 3-25", "Centro", "Cúcuta", "Casa blanca");
        Address second = buildAddress(2L, clientUser, "Av. 0 # 15-40", "Caobos", "Cúcuta", null);
        when(addressRepository.findByUserIdOrderByIdAsc(10L)).thenReturn(List.of(first, second));

        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].streetAddress").value("Calle 10 # 3-25"))
                .andExpect(jsonPath("$[0].neighborhood").value("Centro"))
                .andExpect(jsonPath("$[0].city").value("Cúcuta"))
                .andExpect(jsonPath("$[0].reference").value("Casa blanca"))
                .andExpect(jsonPath("$[0].user").doesNotExist())
                .andExpect(jsonPath("$[0].userId").doesNotExist())
                .andExpect(jsonPath("$[0].email").doesNotExist())
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].reference").value(nullValue()));
    }

    @Test
    void shouldAcceptLowercaseBearerPrefixOnListAddresses() throws Exception {
        when(addressRepository.findByUserIdOrderByIdAsc(10L)).thenReturn(List.of());

        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void shouldGetOwnedAddressById() throws Exception {
        Address address = buildAddress(5L, clientUser, "Calle 10 # 3-25", "Centro", "Cúcuta", "Portón azul");
        when(addressRepository.findById(5L)).thenReturn(Optional.of(address));

        mockMvc.perform(get("/api/addresses/5")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.streetAddress").value("Calle 10 # 3-25"))
                .andExpect(jsonPath("$.neighborhood").value("Centro"))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value("Portón azul"))
                .andExpect(jsonPath("$.user").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist());
    }

    @Test
    void shouldCreateAddressAndReturn201WithFixedCityAndStrictContractSupport() throws Exception {
        AddressRequestDTO request = new AddressRequestDTO();
        request.setStreetAddress("Calle 10 # 3-25, Apto. 402-B (Torre Ñ)");
        request.setNeighborhood("Los Caobos — Sector 2");
        request.setReference("Frente al parque & café #1 / portón azul");

        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> {
            Address saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 11L);
            return saved;
        });

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.streetAddress").value("Calle 10 # 3-25, Apto. 402-B (Torre Ñ)"))
                .andExpect(jsonPath("$.neighborhood").value("Los Caobos — Sector 2"))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value("Frente al parque & café #1 / portón azul"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    @Test
    void shouldCreateAddressAcceptingExactMaxLengthsAndNullBlankReference() throws Exception {
        AddressRequestDTO maxLengthRequest = new AddressRequestDTO();
        maxLengthRequest.setStreetAddress("S".repeat(200));
        maxLengthRequest.setNeighborhood("N".repeat(100));
        maxLengthRequest.setReference("R".repeat(255));

        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> {
            Address saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 12L);
            return saved;
        });

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(maxLengthRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.streetAddress").value("S".repeat(200)))
                .andExpect(jsonPath("$.neighborhood").value("N".repeat(100)))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value("R".repeat(255)));

        AddressRequestDTO blankRefRequest = new AddressRequestDTO();
        blankRefRequest.setStreetAddress("Calle 10 # 3-25");
        blankRefRequest.setNeighborhood("Centro");
        blankRefRequest.setReference("   ");

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankRefRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value(nullValue()));
    }

    @Test
    void shouldIgnoreAdversarialCityUserIdAndIdFieldsOnCreateAndUpdate() throws Exception {
        String adversarialPayload = """
                {
                  "id": 999,
                  "userId": 999,
                  "city": "Bogotá",
                  "streetAddress": "Calle 10 # 3-25",
                  "neighborhood": "Centro",
                  "reference": "Casa blanca"
                }
                """;

        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> {
            Address saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                ReflectionTestUtils.setField(saved, "id", 21L);
            }
            return saved;
        });

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adversarialPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(21))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.userId").doesNotExist());

        Address ownedAddress = buildAddress(5L, clientUser, "Old Street", "Old Barrio", "Cúcuta", null);
        when(addressRepository.findById(5L)).thenReturn(Optional.of(ownedAddress));

        mockMvc.perform(put("/api/addresses/5")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adversarialPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.streetAddress").value("Calle 10 # 3-25"))
                .andExpect(jsonPath("$.neighborhood").value("Centro"))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value("Casa blanca"));

        assertEquals(5L, ownedAddress.getId());
        assertSame(clientUser, ownedAddress.getUser());
        assertEquals("Cúcuta", ownedAddress.getCity());
    }

    @Test
    void shouldUpdateOwnedAddressSuccessfully() throws Exception {
        Address ownedAddress = buildAddress(5L, clientUser, "Calle 10", "Centro", "Cúcuta", "Vieja ref");
        when(addressRepository.findById(5L)).thenReturn(Optional.of(ownedAddress));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AddressRequestDTO request = new AddressRequestDTO();
        request.setStreetAddress("Av. 0 # 20-10");
        request.setNeighborhood("La Riviera");
        request.setReference(null);

        mockMvc.perform(put("/api/addresses/5")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.streetAddress").value("Av. 0 # 20-10"))
                .andExpect(jsonPath("$.neighborhood").value("La Riviera"))
                .andExpect(jsonPath("$.city").value("Cúcuta"))
                .andExpect(jsonPath("$.reference").value(nullValue()));
    }

    @Test
    void shouldDeleteOwnedAddressAndReturn204NoContent() throws Exception {
        Address ownedAddress = buildAddress(5L, clientUser, "Calle 10 # 3-25", "Centro", "Cúcuta", null);
        when(addressRepository.findById(5L)).thenReturn(Optional.of(ownedAddress));

        mockMvc.perform(delete("/api/addresses/5")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(addressRepository).delete(ownedAddress);
        verify(addressRepository).flush();
    }

    @Test
    void shouldReturn403WhenAccessingUpdatingOrDeletingAnotherUsersAddress() throws Exception {
        Address otherAddress = buildAddress(8L, otherClientUser, "Av. Libertadores 12", "Niza", "Cúcuta", null);
        when(addressRepository.findById(8L)).thenReturn(Optional.of(otherAddress));

        mockMvc.perform(get("/api/addresses/8")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(put("/api/addresses/8")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(delete("/api/addresses/8")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        verify(addressRepository, never()).saveAndFlush(any(Address.class));
        verify(addressRepository, never()).delete(any(Address.class));
    }

    @Test
    void shouldReturn404WhenAddressOrOwnerUserDoesNotExist() throws Exception {
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/addresses/999")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Address not found"));

        mockMvc.perform(put("/api/addresses/999")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Address not found"));

        mockMvc.perform(delete("/api/addresses/999")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Address not found"));

        when(userRepository.findById(10L)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("User not found"));
    }

    @Test
    void shouldReturn400ForInvalidNonPositiveOrNonNumericIds() throws Exception {
        mockMvc.perform(get("/api/addresses/0")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/addresses/-1")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/addresses/abc")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put("/api/addresses/0")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(delete("/api/addresses/-5")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldReturn400ForBeanValidationErrorsAndMalformedJson() throws Exception {
        AddressRequestDTO invalidRequest = new AddressRequestDTO();
        invalidRequest.setStreetAddress("");
        invalidRequest.setNeighborhood("b".repeat(101));
        invalidRequest.setReference("r".repeat(256));

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty());

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body"));

        mockMvc.perform(put("/api/addresses/5")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body"));

        verify(addressRepository, never()).saveAndFlush(any(Address.class));
    }

    @Test
    void shouldReturn401ForMissingInvalidExpiredAndWithoutExpJwtTokens() throws Exception {
        mockMvc.perform(get("/api/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String expiredToken = buildExpiredToken("laura@example.com", 10L, Role.CLIENT.name());
        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String tokenWithoutExp = buildTokenWithoutExpiration("laura@example.com", 10L, Role.CLIENT.name());
        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + tokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));
    }

    @Test
    void shouldReturn403WhenAdminCallsAnyAddressEndpoint() throws Exception {
        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/addresses/5")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(put("/api/addresses/5")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(delete("/api/addresses/5")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));
    }

    private AddressRequestDTO buildValidRequest() {
        AddressRequestDTO dto = new AddressRequestDTO();
        dto.setStreetAddress("Calle 10 # 3-25");
        dto.setNeighborhood("Centro");
        dto.setReference("Casa de fachada blanca");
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

    private User buildUser(Long id, String firstName, String lastName, String email, Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPassword("$2a$10$encodedPasswordHash");
        user.setPhone("3001234567");
        user.setRole(role);
        return user;
    }

    private Address buildAddress(
            Long id,
            User user,
            String streetAddress,
            String neighborhood,
            String city,
            String reference) {
        Address address = new Address();
        ReflectionTestUtils.setField(address, "id", id);
        address.setUser(user);
        address.setStreetAddress(streetAddress);
        address.setNeighborhood(neighborhood);
        address.setCity(city);
        address.setReference(reference);
        return address;
    }
}
