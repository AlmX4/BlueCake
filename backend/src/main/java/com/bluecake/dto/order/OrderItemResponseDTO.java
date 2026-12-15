package com.bluecake.dto.order;

import java.math.BigDecimal;

public record OrderItemResponseDTO(
        Long id,
        Long variantId,
        String productName,
        String size,
        String flavor,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal
) {
}
