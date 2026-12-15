package com.bluecake.dto.payment;

import com.bluecake.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Response payload describing one simulated payment attempt.
 */
public record PaymentResponseDTO(
        Long id,
        Long orderId,
        BigDecimal amount,
        PaymentStatus status,
        LocalDateTime createdAt,
        LocalDateTime refundedAt
) {
}
