package com.bluecake.controller;

import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.order.CreateOrderRequestDTO;
import com.bluecake.dto.order.OrderResponseDTO;
import com.bluecake.dto.order.OrderStatusRequestDTO;
import com.bluecake.dto.order.OrderSummaryResponseDTO;
import com.bluecake.enums.OrderStatus;
import com.bluecake.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Orders", description = "Order management endpoints")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a pending order from the authenticated client's cart")
    @ApiResponse(responseCode = "201", description = "Pending order created")
    @ApiResponse(responseCode = "400", description = "Invalid address or delivery date",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required or address belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Cart or delivery address not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Pending order already exists or cart cannot be ordered",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public OrderResponseDTO createOrder(@Valid @RequestBody CreateOrderRequestDTO request) {
        return orderService.createOrder(request);
    }

    @GetMapping("/orders")
    @Operation(summary = "List the authenticated client's orders",
            description = "Returns only the orders owned by the authenticated client, newest first.")
    @ApiResponse(responseCode = "200", description = "Own order summaries")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public List<OrderSummaryResponseDTO> findMyOrders() {
        return orderService.findMyOrders();
    }

    @GetMapping("/orders/{id}")
    @Operation(summary = "Get one of the authenticated client's orders",
            description = "Returns the historical order detail only when it belongs to the authenticated client.")
    @ApiResponse(responseCode = "200", description = "Own order detail")
    @ApiResponse(responseCode = "400", description = "Invalid order id",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required or order belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public OrderResponseDTO getMyOrder(@PathVariable @Positive Long id) {
        return orderService.getMyOrder(id);
    }

    @PostMapping({"/orders/{id}/cancel", "/admin/orders/{id}/cancel"})
    @Operation(summary = "Cancel a pending or confirmed order before preparation",
            description = "Clients cancel their own orders and administrators may cancel any order. Cancelling a confirmed order restores its original ingredient consumption and refunds its approved payment.")
    @ApiResponse(responseCode = "200", description = "Order cancelled")
    @ApiResponse(responseCode = "400", description = "Invalid order id or resulting stock",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Required role missing or order belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Order state or historical data prevents cancellation",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public OrderResponseDTO cancelOrder(@PathVariable @Positive Long id) {
        return orderService.cancelOrder(id);
    }

    @GetMapping("/admin/orders")
    @Operation(summary = "List customer orders filtered by status and order creation dates")
    @ApiResponse(responseCode = "200", description = "Matching order summaries")
    @ApiResponse(responseCode = "400", description = "Invalid status or date range",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "ADMIN role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public List<OrderSummaryResponseDTO> findAdminOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return orderService.findAdminOrders(status, startDate, endDate);
    }

    @GetMapping("/admin/orders/{id}")
    @Operation(summary = "Get an order with historical delivery and item details")
    @ApiResponse(responseCode = "200", description = "Order detail")
    @ApiResponse(responseCode = "400", description = "Invalid order id",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "ADMIN role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public OrderResponseDTO getAdminOrder(@PathVariable @Positive Long id) {
        return orderService.getAdminOrder(id);
    }

    @PatchMapping("/admin/orders/{id}/status")
    @Operation(summary = "Advance an order through preparation, dispatch and delivery",
            description = "Allows only the next operational state. READY and SHIPPED record finished product movements for the order.")
    @ApiResponse(responseCode = "200", description = "Order moved to its next status")
    @ApiResponse(responseCode = "400", description = "Invalid order id or status payload",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "ADMIN role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Transition or finished stock conflicts with the current order state",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public OrderResponseDTO updateAdminOrderStatus(@PathVariable @Positive Long id,
                                                   @Valid @RequestBody OrderStatusRequestDTO request) {
        return orderService.updateAdminOrderStatus(id, request.status());
    }
}
