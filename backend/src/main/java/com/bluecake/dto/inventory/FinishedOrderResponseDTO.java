package com.bluecake.dto.inventory;

/**
 * Response payload describing one finished-product unit assignment for a READY order.
 */
public record FinishedOrderResponseDTO(
        Long orderId,
        Integer quantity
) {
}
