package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.payment.PaymentRequestDTO;
import com.bluecake.dto.payment.PaymentResponseDTO;
import com.bluecake.dto.payment.PaymentResultResponseDTO;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn403ForAdmin() throws Exception {
        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldRegisterApprovedPayment() throws Exception {
        when(paymentService.simulatePayment(eq(1L), any(PaymentRequestDTO.class))).thenReturn(
                new PaymentResultResponseDTO(
                        new PaymentResponseDTO(50L, 1L, new BigDecimal("55000.00"),
                                PaymentStatus.APPROVED, LocalDateTime.of(2026, 12, 15, 10, 5), null),
                        OrderStatus.CONFIRMED));

        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.id").value(50))
                .andExpect(jsonPath("$.payment.orderId").value(1))
                .andExpect(jsonPath("$.payment.amount").value(55000.0))
                .andExpect(jsonPath("$.payment.status").value("APPROVED"))
                .andExpect(jsonPath("$.orderStatus").value("CONFIRMED"));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldRegisterRejectedPayment() throws Exception {
        when(paymentService.simulatePayment(eq(1L), any(PaymentRequestDTO.class))).thenReturn(
                new PaymentResultResponseDTO(
                        new PaymentResponseDTO(51L, 1L, new BigDecimal("55000.00"),
                                PaymentStatus.REJECTED, LocalDateTime.of(2026, 12, 15, 10, 6), null),
                        OrderStatus.PENDING));

        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.status").value("REJECTED"))
                .andExpect(jsonPath("$.orderStatus").value("PENDING"));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn400WhenApprovedIsMissing() throws Exception {
        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403ForAnotherClientsOrder() throws Exception {
        when(paymentService.simulatePayment(eq(1L), any(PaymentRequestDTO.class)))
                .thenThrow(new AccessDeniedException("Access denied: insufficient permissions"));

        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn409WhenOrderCannotBePaid() throws Exception {
        when(paymentService.simulatePayment(eq(1L), any(PaymentRequestDTO.class)))
                .thenThrow(new ConflictException("Order is not pending"));

        mockMvc.perform(post("/api/orders/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldListOwnPaymentAttempts() throws Exception {
        when(paymentService.getOrderPayments(1L)).thenReturn(List.of(
                new PaymentResponseDTO(51L, 1L, new BigDecimal("55000.00"),
                        PaymentStatus.REJECTED, LocalDateTime.of(2026, 12, 15, 10, 6), null)));

        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(51))
                .andExpect(jsonPath("$[0].status").value("REJECTED"));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403WhenListingAnotherClientsPayments() throws Exception {
        when(paymentService.getOrderPayments(1L))
                .thenThrow(new AccessDeniedException("Access denied: insufficient permissions"));

        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn404WhenListingPaymentsOfMissingOrder() throws Exception {
        when(paymentService.getOrderPayments(99L))
                .thenThrow(new ResourceNotFoundException("Order not found"));

        mockMvc.perform(get("/api/orders/99/payments"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldReturn401WhenListingClientPaymentsUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn403WhenAdminListsClientPayments() throws Exception {
        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturnEmptyListWhenListingOwnPaymentsWithNoAttempts() throws Exception {
        when(paymentService.getOrderPayments(1L)).thenReturn(List.of());

        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldListOwnPaymentAttemptsWithMultipleStatusesAndRefundedAt() throws Exception {
        when(paymentService.getOrderPayments(1L)).thenReturn(List.of(
                new PaymentResponseDTO(52L, 1L, new BigDecimal("55000.00"),
                        PaymentStatus.REFUNDED,
                        LocalDateTime.of(2026, 12, 15, 10, 10),
                        LocalDateTime.of(2026, 12, 15, 11, 0)),
                new PaymentResponseDTO(51L, 1L, new BigDecimal("55000.00"),
                        PaymentStatus.REJECTED,
                        LocalDateTime.of(2026, 12, 15, 10, 6),
                        null)));

        mockMvc.perform(get("/api/orders/1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(52))
                .andExpect(jsonPath("$[0].orderId").value(1))
                .andExpect(jsonPath("$[0].amount").value(55000.0))
                .andExpect(jsonPath("$[0].status").value("REFUNDED"))
                .andExpect(jsonPath("$[0].refundedAt").value("2026-12-15T11:00:00"))
                .andExpect(jsonPath("$[1].id").value(51))
                .andExpect(jsonPath("$[1].status").value("REJECTED"))
                .andExpect(jsonPath("$[1].refundedAt").isEmpty());
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn400WhenListingOwnPaymentsWithInvalidOrderId() throws Exception {
        mockMvc.perform(get("/api/orders/0/payments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get("/api/orders/-1/payments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get("/api/orders/abc/payments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldReturn401WhenListingAdminPaymentsUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/admin/orders/1/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403WhenClientListsAdminPayments() throws Exception {
        mockMvc.perform(get("/api/admin/orders/1/payments"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnEmptyListWhenAdminListsPaymentsWithNoAttempts() throws Exception {
        when(paymentService.getAdminOrderPayments(1L)).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/orders/1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldListAdminPaymentAttemptsWithMultipleStatusesAndRefundedAt() throws Exception {
        when(paymentService.getAdminOrderPayments(1L)).thenReturn(List.of(
                new PaymentResponseDTO(53L, 1L, new BigDecimal("55000.00"),
                        PaymentStatus.REFUNDED,
                        LocalDateTime.of(2026, 12, 15, 10, 12),
                        LocalDateTime.of(2026, 12, 15, 12, 0)),
                new PaymentResponseDTO(52L, 1L, new BigDecimal("55000.00"),
                        PaymentStatus.APPROVED,
                        LocalDateTime.of(2026, 12, 15, 10, 10),
                        null),
                new PaymentResponseDTO(51L, 1L, new BigDecimal("55000.00"),
                        PaymentStatus.REJECTED,
                        LocalDateTime.of(2026, 12, 15, 10, 6),
                        null)));

        mockMvc.perform(get("/api/admin/orders/1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(53))
                .andExpect(jsonPath("$[0].orderId").value(1))
                .andExpect(jsonPath("$[0].amount").value(55000.0))
                .andExpect(jsonPath("$[0].status").value("REFUNDED"))
                .andExpect(jsonPath("$[0].refundedAt").value("2026-12-15T12:00:00"))
                .andExpect(jsonPath("$[1].id").value(52))
                .andExpect(jsonPath("$[1].status").value("APPROVED"))
                .andExpect(jsonPath("$[1].refundedAt").isEmpty())
                .andExpect(jsonPath("$[2].id").value(51))
                .andExpect(jsonPath("$[2].status").value("REJECTED"))
                .andExpect(jsonPath("$[2].refundedAt").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenAdminListsPaymentsWithInvalidOrderId() throws Exception {
        mockMvc.perform(get("/api/admin/orders/0/payments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get("/api/admin/orders/-1/payments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get("/api/admin/orders/abc/payments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404WhenAdminListsPaymentsOfMissingOrder() throws Exception {
        when(paymentService.getAdminOrderPayments(99L))
                .thenThrow(new ResourceNotFoundException("Order not found"));

        mockMvc.perform(get("/api/admin/orders/99/payments"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldPermitPaymentPageAndScript() throws Exception {
        mockMvc.perform(get("/pages/payment.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/store/payment.js"))
                .andExpect(status().isOk());
    }
}
