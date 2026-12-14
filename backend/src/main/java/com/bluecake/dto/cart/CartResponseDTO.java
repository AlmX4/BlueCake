package com.bluecake.dto.cart;

import java.math.BigDecimal;
import java.util.List;

public record CartResponseDTO(
        Long id,
        List<CartItemResponseDTO> items,
        BigDecimal subtotal,
        Boolean locked,
        Long pendingOrderId,
        Boolean available
) {
}
