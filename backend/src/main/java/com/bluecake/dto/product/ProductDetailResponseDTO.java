package com.bluecake.dto.product;

import java.util.List;

public record ProductDetailResponseDTO(
        Long id,
        Long categoryId,
        String categoryName,
        String name,
        String description,
        String imageUrl,
        Boolean active,
        List<VariantResponseDTO> variants
) {
}
