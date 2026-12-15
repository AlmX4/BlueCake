package com.bluecake.dto.payment;

import com.bluecake.enums.OrderStatus;

/**
 * Response payload for a simulated payment attempt and the resulting order status.
 */
public record PaymentResultResponseDTO(
        PaymentResponseDTO payment,
        OrderStatus orderStatus
) {
}
