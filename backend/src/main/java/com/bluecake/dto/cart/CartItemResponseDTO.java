package com.bluecake.dto.cart;

import java.math.BigDecimal;

public record CartItemResponseDTO(
        Long id,
        Long variantId,
        String productName,
        String imageUrl,
        String size,
        String flavor,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal
) {
}
