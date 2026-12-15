package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.report.TopProductResponseDTO;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.enums.Role;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.repository.ReportRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.ReportService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReportController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        CustomUserDetailsService.class,
        CurrentUserProvider.class,
        ReportService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class ReportControllerTest {

    private static final String AUTH_REQUIRED_MSG = "Authentication is required or token is invalid";
    private static final String ACCESS_DENIED_MSG = "Access denied: insufficient permissions";
    private static final Pageable TOP_FIVE_PAGEABLE = PageRequest.of(0, 5);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private ReportRepository reportRepository;

    private String adminToken;
    private String clientToken;

    @BeforeEach
    void setUp() {
        User admin = buildUser(1L, "admin@bluecake.local", Role.ADMIN);
        User client = buildUser(10L, "laura@example.com", Role.CLIENT);

        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(client));

        adminToken = jwtService.generateToken(admin);
        clientToken = jwtService.generateToken(client);
    }

    @Test
    void shouldReturnSalesSummaryWithoutDateFiltersForAdmin() throws Exception {
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(new BigDecimal("115000.00"));
        when(reportRepository.countOrders(null, null)).thenReturn(4L);

        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(115000.00))
                .andExpect(jsonPath("$.totalOrders").value(4));
    }

    @Test
    void shouldReturnSalesSummaryWithDateFiltersForAdmin() throws Exception {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime endExclusive = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, start, endExclusive))
                .thenReturn(new BigDecimal("230000.50"));
        when(reportRepository.countOrders(start, endExclusive)).thenReturn(6L);

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("startDate", "2026-12-01")
                        .param("endDate", "2026-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(230000.50))
                .andExpect(jsonPath("$.totalOrders").value(6));
    }

    @Test
    void shouldAcceptCaseInsensitiveBearerPrefixForAdmin() throws Exception {
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(BigDecimal.ZERO);
        when(reportRepository.countOrders(null, null)).thenReturn(0L);

        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(0.00))
                .andExpect(jsonPath("$.totalOrders").value(0));
    }

    @Test
    void shouldAcceptMaxMysqlDate99991231AsEndDate() throws Exception {
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(new BigDecimal("85000.00"));
        when(reportRepository.countOrders(null, null)).thenReturn(2L);

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("endDate", "9999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(85000.00))
                .andExpect(jsonPath("$.totalOrders").value(2));

        LocalDateTime maxStart = LocalDateTime.of(9999, 12, 31, 0, 0);
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, maxStart, null))
                .thenReturn(new BigDecimal("45000.00"));
        when(reportRepository.countOrders(maxStart, null)).thenReturn(1L);

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("startDate", "9999-12-31")
                        .param("endDate", "9999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(45000.00))
                .andExpect(jsonPath("$.totalOrders").value(1));
    }

    @Test
    void shouldReturn400ForInvalidDateStringsInvertedRangeAndOutOfBoundsDates() throws Exception {
        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("startDate", "not-a-date")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'startDate'"));

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("endDate", "2026-02-30")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'endDate'"));

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("startDate", "2026-12-31")
                        .param("endDate", "2026-12-01")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("startDate must not be after endDate"));

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("startDate", "0999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/admin/reports/summary")
                        .param("endDate", "0999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(reportRepository, never()).sumEffectiveSales(any(), any(), any(), any(), any());
        verify(reportRepository, never()).countOrders(any(), any());
    }

    @Test
    void shouldReturn401ForMissingMalformedExpiredAndNoExpTokens() throws Exception {
        mockMvc.perform(get("/api/admin/reports/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String expiredAdminToken = buildExpiredToken("admin@bluecake.local", 1L, Role.ADMIN.name());
        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer " + expiredAdminToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String tokenWithoutExp = buildTokenWithoutExpiration("admin@bluecake.local", 1L, Role.ADMIN.name());
        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer " + tokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        verify(reportRepository, never()).sumEffectiveSales(any(), any(), any(), any(), any());
        verify(reportRepository, never()).countOrders(any(), any());
    }

    @Test
    void shouldReturn403ForClientRole() throws Exception {
        mockMvc.perform(get("/api/admin/reports/summary")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        verify(reportRepository, never()).sumEffectiveSales(any(), any(), any(), any(), any());
        verify(reportRepository, never()).countOrders(any(), any());
    }

    @Test
    void shouldReturnTopProductsWithoutDateFiltersForAdmin() throws Exception {
        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of(
                        new TopProductResponseDTO(1L, "Torta de Chocolate", 14L),
                        new TopProductResponseDTO(2L, "Cheesecake de Fresa", 9L)
                ));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].productId").value(1))
                .andExpect(jsonPath("$[0].productName").value("Torta de Chocolate"))
                .andExpect(jsonPath("$[0].unitsSold").value(14))
                .andExpect(jsonPath("$[1].productId").value(2))
                .andExpect(jsonPath("$[1].productName").value("Cheesecake de Fresa"))
                .andExpect(jsonPath("$[1].unitsSold").value(9));
    }

    @Test
    void shouldReturnTopProductsWithDateFiltersForAdmin() throws Exception {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime endExclusive = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                start, endExclusive, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of(
                        new TopProductResponseDTO(3L, "Red Velvet", 7L)
                ));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("startDate", "2026-12-01")
                        .param("endDate", "2026-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(3))
                .andExpect(jsonPath("$[0].productName").value("Red Velvet"))
                .andExpect(jsonPath("$[0].unitsSold").value(7));
    }

    @Test
    void shouldReturnEmptyListAndAcceptCaseInsensitiveBearerForTopProducts() throws Exception {
        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldAcceptMaxMysqlDate99991231ForTopProducts() throws Exception {
        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of(new TopProductResponseDTO(5L, "Tres Leches", 4L)));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("endDate", "9999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(5));

        LocalDateTime maxStart = LocalDateTime.of(9999, 12, 31, 0, 0);
        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                maxStart, null, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of(new TopProductResponseDTO(6L, "Brownie", 2L)));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("startDate", "9999-12-31")
                        .param("endDate", "9999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(6));
    }

    @Test
    void shouldReturn400ForTopProductsInvalidDateStringsInvertedRangeAndOutOfBoundsDates() throws Exception {
        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("startDate", "not-a-date")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'startDate'"));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("endDate", "2026-02-30")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'endDate'"));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("startDate", "2026-12-31")
                        .param("endDate", "2026-12-01")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("startDate must not be after endDate"));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("startDate", "0999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .param("endDate", "0999-12-31")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(reportRepository, never()).findTopProducts(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldReturn401ForTopProductsMissingMalformedExpiredAndNoExpTokens() throws Exception {
        mockMvc.perform(get("/api/admin/reports/top-products"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String expiredAdminToken = buildExpiredToken("admin@bluecake.local", 1L, Role.ADMIN.name());
        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer " + expiredAdminToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        String tokenWithoutExp = buildTokenWithoutExpiration("admin@bluecake.local", 1L, Role.ADMIN.name());
        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer " + tokenWithoutExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(AUTH_REQUIRED_MSG));

        verify(reportRepository, never()).findTopProducts(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldReturn403ForTopProductsWithClientRole() throws Exception {
        mockMvc.perform(get("/api/admin/reports/top-products")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(ACCESS_DENIED_MSG));

        verify(reportRepository, never()).findTopProducts(any(), any(), any(), any(), any(), any());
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
}
