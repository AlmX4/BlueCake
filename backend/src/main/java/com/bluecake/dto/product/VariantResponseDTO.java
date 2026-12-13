package com.bluecake.dto.product;

import java.math.BigDecimal;

public record VariantResponseDTO(
        Long id,
        Long productId,
        String size,
        String flavor,
        BigDecimal price,
        Boolean active,
        Boolean available,
        Integer availableQuantity
) {
}
