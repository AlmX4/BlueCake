package com.bluecake.dto.order;

import java.time.LocalDateTime;

public record DeliveryResponseDTO(
        String recipientName,
        String recipientPhone,
        String deliveryAddress,
        String deliveryNeighborhood,
        String deliveryCity,
        String deliveryReference,
        LocalDateTime deliveryDate
) {
}
