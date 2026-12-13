package com.bluecake.dto.recipe;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Request payload for adding an ingredient to a product variant's recipe.
 */
public record RecipeDetailRequestDTO(
        @NotNull(message = "Ingredient id is required")
        @Positive(message = "Ingredient id must be positive")
        Long ingredientId,
        @NotNull(message = "Quantity is required")
        Double quantity
) {
}
