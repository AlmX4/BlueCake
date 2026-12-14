package com.bluecake.dto.cart;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddCartItemRequestDTO(
        @NotNull(message = "Variant id is required")
        @Positive(message = "Variant id must be a positive number")
        Long variantId,
        @NotNull(message = "Quantity is required")
        @Positive(message = "Quantity must be a positive integer")
        Integer quantity
) {
}
