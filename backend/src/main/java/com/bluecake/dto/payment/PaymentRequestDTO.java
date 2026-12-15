package com.bluecake.dto.payment;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for a simulated payment attempt.
 */
public record PaymentRequestDTO(
        @NotNull(message = "Approved flag is required")
        Boolean approved
) {
}
