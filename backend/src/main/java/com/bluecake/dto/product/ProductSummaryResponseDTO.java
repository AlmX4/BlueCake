package com.bluecake.dto.product;

import java.math.BigDecimal;

public record ProductSummaryResponseDTO(
        Long id,
        String name,
        Long categoryId,
        String categoryName,
        String imageUrl,
        BigDecimal minPrice,
        Boolean available
) {
}
