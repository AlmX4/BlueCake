package com.bluecake.controller;

import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.payment.PaymentRequestDTO;
import com.bluecake.dto.payment.PaymentResponseDTO;
import com.bluecake.dto.payment.PaymentResultResponseDTO;
import com.bluecake.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller for simulated payments and payment history endpoints.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Payments", description = "Simulated payment attempts and payment history endpoints")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/orders/{orderId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a simulated payment attempt",
            description = "approved=false registers a rejected attempt; approved=true confirms the order atomically.")
    @ApiResponse(responseCode = "201", description = "Payment attempt registered")
    @ApiResponse(responseCode = "400", description = "Invalid order id or payment payload",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required or order belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Order not pending, expired delivery window, unavailable stock or duplicate approval",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public PaymentResultResponseDTO simulatePayment(
            @PathVariable @Positive Long orderId,
            @Valid @RequestBody PaymentRequestDTO request) {
        return paymentService.simulatePayment(orderId, request);
    }

    @GetMapping("/orders/{orderId}/payments")
    @Operation(summary = "List the payment attempts of an authenticated client's order",
            description = "Returns the payment attempts of the requested own order, newest first.")
    @ApiResponse(responseCode = "200", description = "Payment attempts listed")
    @ApiResponse(responseCode = "400", description = "Invalid order id",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required or order belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public List<PaymentResponseDTO> getOrderPayments(@PathVariable @Positive Long orderId) {
        return paymentService.getOrderPayments(orderId);
    }

    @GetMapping("/admin/orders/{orderId}/payments")
    @Operation(summary = "List the payment attempts of any order",
            description = "Returns the payment attempts of the requested order, newest first.")
    @ApiResponse(responseCode = "200", description = "Payment attempts listed")
    @ApiResponse(responseCode = "400", description = "Invalid order id",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "ADMIN role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Order not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public List<PaymentResponseDTO> getAdminOrderPayments(@PathVariable @Positive Long orderId) {
        return paymentService.getAdminOrderPayments(orderId);
    }
}
