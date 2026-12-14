package com.bluecake.controller;

import com.bluecake.dto.cart.AddCartItemRequestDTO;
import com.bluecake.dto.cart.CartResponseDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Cart", description = "Client shopping cart endpoints")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @PostMapping("/cart/items")
    @Operation(summary = "Add a product variant to the authenticated client's cart")
    @ApiResponse(responseCode = "200", description = "Cart updated with the added item")
    @ApiResponse(responseCode = "400", description = "Invalid cart item data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Cart or product variant not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Cart is locked by a pending order or item is unavailable",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CartResponseDTO addItem(@Valid @RequestBody AddCartItemRequestDTO request) {
        return cartService.addItem(request);
    }
}
