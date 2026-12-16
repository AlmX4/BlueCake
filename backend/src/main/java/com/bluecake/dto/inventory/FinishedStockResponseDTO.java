package com.bluecake.dto.inventory;

import java.util.List;

/**
 * Response payload describing the current finished stock of a product variant.
 */
public record FinishedStockResponseDTO(
        Long variantId,
        String productName,
        String size,
        String flavor,
        Integer finishedStock,
        List<FinishedOrderResponseDTO> orders
) {
}
