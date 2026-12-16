package com.bluecake.security;

import com.bluecake.dto.address.AddressResponseDTO;
import com.bluecake.dto.cart.CartResponseDTO;
import com.bluecake.dto.category.CategoryResponseDTO;
import com.bluecake.dto.payment.PaymentResponseDTO;
import com.bluecake.dto.product.ProductDetailResponseDTO;
import com.bluecake.dto.product.ProductSummaryResponseDTO;
import com.bluecake.dto.report.ReportSummaryResponseDTO;
import com.bluecake.dto.report.TopProductResponseDTO;
import com.bluecake.dto.user.UpdateProfileRequestDTO;
import com.bluecake.dto.user.UserResponseDTO;
import com.bluecake.entity.User;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.enums.Role;
import com.bluecake.repository.UserRepository;
import com.bluecake.service.AddressService;
import com.bluecake.service.CartService;
import com.bluecake.service.CategoryService;
import com.bluecake.service.PaymentService;
import com.bluecake.service.ProductService;
import com.bluecake.service.ReportService;
import com.bluecake.service.UserService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(RoleAccessSecurityIntegrationTest.TestSecurityEndpointsConfig.class)
class RoleAccessSecurityIntegrationTest {

    private static final String AUTH_REQUIRED_MSG = "Authentication is required or token is invalid";
    private static final String ACCESS_DENIED_MSG = "Access denied: insufficient permissions";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private CurrentUserProvider currentUserProvider;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AddressService addressService;

    @MockitoBean
    private CartService cartService;

    @MockitoBean
    private ReportService reportService;

    @MockitoBean
    private PaymentService paymentService;

    private User clientUser;
    private User adminUser;
    private String clientToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        clientUser = buildUser(10L, "laura@example.com", Role.CLIENT);
        adminUser = buildUser(1L, "admin@bluecake.local", Role.ADMIN);

        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(clientUser));
        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(adminUser));

        clientToken = jwtService.generateToken(clientUser);
        adminToken = jwtService.generateToken(adminUser);
    }

    @Test
    void shouldPermitPublicCatalogRoutesWithoutTokenAndEvenWithExpiredToken() throws Exception {
        String expiredToken = buildExpiredToken("laura@example.com", 10L, Role.CLIENT.name());
        when(categoryService.list()).thenReturn(List.of(new CategoryResponseDTO(1L, "Tortas", null)));

        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Tortas"));

        when(productService.listCatalog(null, null)).thenReturn(List.of(
                new ProductSummaryResponseDTO(1L, "Torta", 1L, "Tortas", "https://example.test/torta.jpg", null, false)));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Torta"))
                .andExpect(jsonPath("$[0].available").value(false));

        when(productService.getPublicDetail(42L)).thenReturn(new ProductDetailResponseDTO(
                42L, 1L, "Tortas", "Torta", "Torta de prueba",
                "https://example.test/torta.jpg", true, List.of()));

        mockMvc.perform(get("/api/products/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.variants").isEmpty());

        mockMvc.perform(get("/api/products/42")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.variants").isEmpty());
    }

    @Test
    void shouldRejectNonPublicSiblingCatalogRoutesWhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/products/1/extra"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(post("/api/categories"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));
    }

    @Test
    void shouldAllowBothClientAndAdminOnAuthMeRoutesAndRejectInvalidTokens() throws Exception {
        stubUserServiceFromCurrentPrincipal();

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

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.role").value("CLIENT"));

        String validProfileBody = """
                {
                  "firstName": "Admin",
                  "lastName": "BlueCake",
                  "email": "admin@bluecake.local",
                  "phone": "3000000000"
                }
                """;

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProfileBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void shouldRestrictClientRoutesToClientRoleOnly() throws Exception {
        when(cartService.getCart()).thenReturn(
                new CartResponseDTO(100L, List.of(), new BigDecimal("0.00"), false, null, false));

        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.subtotal").value(0.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.available").value(false));

        when(addressService.listMyAddresses()).thenReturn(List.of(
                new AddressResponseDTO(1L, "Calle 10 # 3-25", "Centro", "Cúcuta", "Casa blanca")));

        mockMvc.perform(get("/api/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].streetAddress").value("Calle 10 # 3-25"))
                .andExpect(jsonPath("$[0].city").value("Cúcuta"));

        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));
    }

    @Test
    void shouldRestrictAdminRoutesToAdminRoleOnly() throws Exception {
        when(userService.getRegisteredClients()).thenReturn(List.of(
                new UserResponseDTO(
                        10L,
                        "Laura",
                        "Torres",
                        "laura@example.com",
                        "3001234567",
                        Role.CLIENT
                )
        ));

        when(reportService.getSalesSummary(null, null)).thenReturn(
                new ReportSummaryResponseDTO(new BigDecimal("115000.00"), 3L)
        );
        when(reportService.getTopProducts(null, null)).thenReturn(List.of(
                new TopProductResponseDTO(1L, "Torta de Chocolate", 12L)
        ));

        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/reports/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/reports/top-products"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].firstName").value("Laura"))
                .andExpect(jsonPath("$[0].lastName").value("Torres"))
                .andExpect(jsonPath("$[0].email").value("laura@example.com"))
                .andExpect(jsonPath("$[0].phone").value("3001234567"))
                .andExpect(jsonPath("$[0].role").value("CLIENT"))
                .andExpect(jsonPath("$[0].password").doesNotExist());

        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(115000.00))
                .andExpect(jsonPath("$.totalOrders").value(3));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(1))
                .andExpect(jsonPath("$[0].productName").value("Torta de Chocolate"))
                .andExpect(jsonPath("$[0].unitsSold").value(12));
    }

    @Test
    void shouldRestrictPaymentHistoryRoutesByRoleWithRealJwt() throws Exception {
        PaymentResponseDTO attempt = new PaymentResponseDTO(
                50L,
                1L,
                new BigDecimal("55000.00"),
                PaymentStatus.APPROVED,
                LocalDateTime.of(2026, 12, 15, 10, 5),
                null);
        when(paymentService.getOrderPayments(1L)).thenReturn(List.of(attempt));
        when(paymentService.getAdminOrderPayments(1L)).thenReturn(List.of(attempt));

        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/orders/1/payments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/orders/1/payments")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(50))
                .andExpect(jsonPath("$[0].status").value("APPROVED"));

        mockMvc.perform(get("/api/admin/orders/1/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/orders/1/payments")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/admin/orders/1/payments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(50))
                .andExpect(jsonPath("$[0].status").value("APPROVED"));
    }

    @Test
    void shouldInvalidateOldJwtWhenUserEmailChangesInPersistence() throws Exception {
        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));
    }

    @Test
    void shouldEnforceOwnershipChecksViaCurrentUserProvider() throws Exception {
        mockMvc.perform(get("/api/orders/owner-check/10")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(10));

        mockMvc.perform(get("/api/orders/owner-check/20")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/test/owner-or-admin/10")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(10));

        mockMvc.perform(get("/api/test/owner-or-admin/20")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        mockMvc.perform(get("/api/test/owner-or-admin/20")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(20));
    }

    @Test
    void shouldRejectSignedJwtWithoutExpirationClaimOnProtectedRoutes() throws Exception {
        String tokenWithoutExp = buildTokenWithoutExpiration("laura@example.com", 10L, Role.CLIENT.name());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + tokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + tokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));
    }

    @Test
    void shouldAuthenticateSameJwtWithCaseInsensitiveBearerPrefix() throws Exception {
        stubUserServiceFromCurrentPrincipal();

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.role").value("CLIENT"));

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.role").value("CLIENT"));
    }

    private void stubUserServiceFromCurrentPrincipal() {
        when(userService.getCurrentUserProfile()).thenAnswer(invocation -> {
            AuthenticatedUser current = currentUserProvider.getCurrentUser();
            return new UserResponseDTO(
                    current.getId(),
                    "Test",
                    "User",
                    current.getEmail(),
                    "3001234567",
                    current.getRole()
            );
        });
        when(userService.updateCurrentUserProfile(any(UpdateProfileRequestDTO.class))).thenAnswer(invocation -> {
            AuthenticatedUser current = currentUserProvider.getCurrentUser();
            UpdateProfileRequestDTO request = invocation.getArgument(0);
            return new UserResponseDTO(
                    current.getId(),
                    request.getFirstName(),
                    request.getLastName(),
                    request.getEmail(),
                    request.getPhone(),
                    current.getRole()
            );
        });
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

    private User buildUser(Long id, String email, Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFirstName("Test");
        user.setLastName("User");
        user.setEmail(email);
        user.setPassword("$2a$10$encodedPasswordHash");
        user.setPhone("3001234567");
        user.setRole(role);
        return user;
    }

    @TestConfiguration
    static class TestSecurityEndpointsConfig {

        @Bean
        TestSecurityProbeController testSecurityProbeController(CurrentUserProvider currentUserProvider) {
            return new TestSecurityProbeController(currentUserProvider);
        }
    }

    @RestController
    static class TestSecurityProbeController {

        private final CurrentUserProvider currentUserProvider;

        TestSecurityProbeController(CurrentUserProvider currentUserProvider) {
            this.currentUserProvider = currentUserProvider;
        }

        @PostMapping("/api/categories")
        Map<String, Object> postCategories() {
            return Map.of("route", "post-categories");
        }

        @GetMapping("/api/products/{id}/extra")
        Map<String, Object> nonPublicProductExtra(@PathVariable Long id) {
            return Map.of("route", "non-public-product-extra-" + id);
        }

        @GetMapping("/api/orders/owner-check/{ownerId}")
        Map<String, Object> checkOwner(@PathVariable Long ownerId) {
            currentUserProvider.assertOwner(ownerId);
            return Map.of("ownerId", ownerId);
        }

        @GetMapping("/api/test/owner-or-admin/{ownerId}")
        Map<String, Object> checkOwnerOrAdmin(@PathVariable Long ownerId) {
            currentUserProvider.assertOwnerOrAdmin(ownerId);
            return Map.of("ownerId", ownerId);
        }
    }
}
