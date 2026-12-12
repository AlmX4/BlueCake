package com.bluecake.dto.product;

public record ProductResponseDTO(
        Long id,
        Long categoryId,
        String categoryName,
        String name,
        String description,
        String imageUrl,
        Boolean active
) {
}
