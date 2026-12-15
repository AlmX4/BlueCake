package com.bluecake.dto.order;

import com.bluecake.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponseDTO(
        Long id,
        Long userId,
        OrderStatus status,
        List<OrderItemResponseDTO> items,
        BigDecimal subtotal,
        BigDecimal deliveryFee,
        BigDecimal total,
        DeliveryResponseDTO delivery,
        LocalDateTime createdAt,
        LocalDateTime confirmedAt,
        LocalDateTime deliveredAt,
        LocalDateTime cancelledAt
) {
}
