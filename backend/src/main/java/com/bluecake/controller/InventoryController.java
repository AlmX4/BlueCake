package com.bluecake.controller;

import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.inventory.FinishedStockResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.dto.inventory.ProductMovementResponseDTO;
import com.bluecake.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Administrative REST controller for inventory movements and stock queries.
 */
@RestController
@RequestMapping("/api/admin/inventory")
@Tag(name = "Inventory", description = "Administrative inventory queries and manual movement endpoints")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/ingredient-movements")
    @Operation(
            summary = "Register a manual ingredient movement",
            description = "Registers an immutable manual IN or OUT movement, updates the ingredient "
                    + "stock atomically and returns the persisted movement.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Movement registered"),
            @ApiResponse(responseCode = "400", description = "Invalid input data or disallowed movement combination",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "403", description = "Admin role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Ingredient not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "409", description = "Outbound movement exceeds available stock",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public ResponseEntity<IngredientMovementResponseDTO> registerManualMovement(
            @Valid @RequestBody IngredientMovementRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inventoryService.registerManualMovement(request));
    }

    @GetMapping("/ingredient-movements")
    @Operation(summary = "List all ingredient movements",
            description = "Returns manual and order-related ingredient movements, newest first.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Ingredient movement history"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "403", description = "Admin role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public ResponseEntity<List<IngredientMovementResponseDTO>> listIngredientMovements() {
        return ResponseEntity.ok(inventoryService.listIngredientMovements());
    }

    @GetMapping("/product-movements")
    @Operation(summary = "List all finished-product movements",
            description = "Returns production and shipment movements of finished products, newest first.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Finished-product movement history"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "403", description = "Admin role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public ResponseEntity<List<ProductMovementResponseDTO>> listProductMovements() {
        return ResponseEntity.ok(inventoryService.listProductMovements());
    }

    @GetMapping("/finished-products")
    @Operation(summary = "List finished stock by variant",
            description = "Returns current finished stock and the READY orders that hold each variant.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Finished stock by variant"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "403", description = "Admin role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public ResponseEntity<List<FinishedStockResponseDTO>> listFinishedProducts() {
        return ResponseEntity.ok(inventoryService.listFinishedStock());
    }
}
