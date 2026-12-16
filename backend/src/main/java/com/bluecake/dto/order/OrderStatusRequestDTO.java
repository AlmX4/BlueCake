package com.bluecake.dto.order;

import com.bluecake.enums.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record OrderStatusRequestDTO(@NotNull(message = "Order status is required") OrderStatus status) {
}
