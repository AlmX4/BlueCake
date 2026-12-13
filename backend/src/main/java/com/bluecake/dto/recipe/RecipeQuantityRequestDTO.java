package com.bluecake.dto.recipe;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for updating the quantity of an existing recipe detail.
 */
public record RecipeQuantityRequestDTO(
        @NotNull(message = "Quantity is required")
        Double quantity
) {
}
