package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.order.DeliveryResponseDTO;
import com.bluecake.dto.order.OrderItemResponseDTO;
import com.bluecake.dto.order.OrderResponseDTO;
import com.bluecake.dto.order.OrderSummaryResponseDTO;
import com.bluecake.enums.OrderStatus;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn403ForAdminOnClientOrders() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturnOwnOrdersForClient() throws Exception {
        when(orderService.findMyOrders()).thenReturn(List.of(
                new OrderSummaryResponseDTO(5L, 10L, OrderStatus.PENDING, new BigDecimal("55000.00"),
                        LocalDateTime.of(2026, 12, 15, 10, 0),
                        LocalDateTime.of(2026, 12, 20, 15, 0))
        ));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].userId").value(10))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].total").value(55000.0));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturnOwnOrderDetail() throws Exception {
        when(orderService.getMyOrder(5L)).thenReturn(sampleOrder());

        mockMvc.perform(get("/api/orders/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.userId").value(10))
                .andExpect(jsonPath("$.items[0].productName").value("Torta"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.delivery.recipientName").value("Laura Torres"))
                .andExpect(jsonPath("$.total").value(55000.0));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403WhenOrderBelongsToAnotherClient() throws Exception {
        when(orderService.getMyOrder(5L))
                .thenThrow(new AccessDeniedException("Access denied: insufficient permissions"));

        mockMvc.perform(get("/api/orders/5"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn404WhenOrderDoesNotExist() throws Exception {
        when(orderService.getMyOrder(99L)).thenThrow(new ResourceNotFoundException("Order not found"));

        mockMvc.perform(get("/api/orders/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn400WhenOrderIdIsNotPositive() throws Exception {
        mockMvc.perform(get("/api/orders/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldPermitOrderPagesAndScripts() throws Exception {
        mockMvc.perform(get("/pages/orders.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/store/orders.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/pages/order-detail.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/store/order-detail.js"))
                .andExpect(status().isOk());
    }

    private OrderResponseDTO sampleOrder() {
        return new OrderResponseDTO(
                5L,
                10L,
                OrderStatus.PENDING,
                List.of(new OrderItemResponseDTO(1L, 101L, "Torta", "Mediana", "Chocolate",
                        2, new BigDecimal("25000.00"), new BigDecimal("50000.00"))),
                new BigDecimal("50000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("55000.00"),
                new DeliveryResponseDTO("Laura Torres", "3001234567", "Calle 1 # 2-3", "Centro",
                        "Cúcuta", "Torre A", LocalDateTime.of(2026, 12, 20, 15, 0)),
                LocalDateTime.of(2026, 12, 15, 10, 0),
                null,
                null,
                null);
    }
}
