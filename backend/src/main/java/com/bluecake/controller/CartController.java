package com.bluecake.controller;

import com.bluecake.dto.cart.AddCartItemRequestDTO;
import com.bluecake.dto.cart.CartResponseDTO;
import com.bluecake.dto.cart.UpdateCartItemRequestDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

    @GetMapping("/cart")
    @Operation(summary = "Get the authenticated client's cart")
    @ApiResponse(responseCode = "200", description = "Cart retrieved")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Cart not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CartResponseDTO getCart() {
        return cartService.getCart();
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

    @PutMapping("/cart/items/{id}")
    @Operation(summary = "Update the quantity of an item in the authenticated client's cart")
    @ApiResponse(responseCode = "200", description = "Cart updated with the new item quantity")
    @ApiResponse(responseCode = "400", description = "Invalid cart item id or quantity",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required or item belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Cart or cart item not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Cart is locked by a pending order or item is unavailable",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CartResponseDTO updateItem(
            @PathVariable @Positive Long id,
            @Valid @RequestBody UpdateCartItemRequestDTO request) {
        return cartService.updateItem(id, request);
    }

    @DeleteMapping("/cart/items/{id}")
    @Operation(summary = "Remove an item from the authenticated client's cart")
    @ApiResponse(responseCode = "200", description = "Cart updated after removing the item")
    @ApiResponse(responseCode = "400", description = "Invalid cart item id",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required or item belongs to another client",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Cart or cart item not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Cart is locked by a pending order",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CartResponseDTO deleteItem(@PathVariable @Positive Long id) {
        return cartService.deleteItem(id);
    }

    @DeleteMapping("/cart/items")
    @Operation(summary = "Clear all items from the authenticated client's cart")
    @ApiResponse(responseCode = "200", description = "Cart cleared")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Cart not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Cart is locked by a pending order",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CartResponseDTO clearCart() {
        return cartService.clearCart();
    }
}
