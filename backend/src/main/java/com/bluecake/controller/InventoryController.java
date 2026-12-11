package com.bluecake.controller;

import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administrative REST controller for inventory movements.
 */
@RestController
@RequestMapping("/api/admin/inventory")
@Tag(name = "Inventory", description = "Administrative inventory movement endpoints")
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
}
