package com.bluecake.dto.cart;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateCartItemRequestDTO(
        @NotNull(message = "Quantity is required")
        @Positive(message = "Quantity must be a positive integer")
        Integer quantity
) {
}
