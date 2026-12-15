package com.bluecake.dto.order;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDateTime;

public record CreateOrderRequestDTO(
        @NotNull(message = "Address id is required")
        @Positive(message = "Address id must be a positive number")
        Long addressId,
        @NotNull(message = "Delivery date is required")
        LocalDateTime deliveryDate
) {
}
