package com.bluecake.dto.recipe;

import java.util.List;

/**
 * Response payload describing the complete recipe of a product variant.
 */
public record RecipeResponseDTO(
        Long variantId,
        List<RecipeDetailResponseDTO> ingredients
) {
}
