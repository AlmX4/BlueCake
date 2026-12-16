package com.bluecake.dto.inventory;

import com.bluecake.enums.MovementType;
import com.bluecake.enums.ProductMovementReason;

import java.time.LocalDateTime;

/**
 * Response payload describing one immutable finished-product movement.
 */
public record ProductMovementResponseDTO(
        Long id,
        Long orderItemId,
        Long orderId,
        Long variantId,
        String productName,
        String size,
        String flavor,
        MovementType type,
        ProductMovementReason reason,
        Integer quantity,
        String description,
        LocalDateTime createdAt
) {
}
