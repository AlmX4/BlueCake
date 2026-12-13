package com.bluecake.dto.recipe;

import com.bluecake.enums.UnitOfMeasure;

/**
 * Response payload describing one ingredient inside a product variant's recipe.
 */
public record RecipeDetailResponseDTO(
        Long id,
        Long ingredientId,
        String ingredientName,
        UnitOfMeasure unitOfMeasure,
        Double quantity
) {
}
