package com.bluecake.dto.order;

import com.bluecake.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderSummaryResponseDTO(
        Long id,
        Long userId,
        OrderStatus status,
        BigDecimal total,
        LocalDateTime createdAt,
        LocalDateTime deliveryDate
) {
}
