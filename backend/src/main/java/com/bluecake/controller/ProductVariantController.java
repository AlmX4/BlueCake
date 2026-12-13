package com.bluecake.controller;

import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.product.VariantRequestDTO;
import com.bluecake.dto.product.VariantResponseDTO;
import com.bluecake.service.ProductVariantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Product variants")
@ApiResponse(responseCode = "400", description = "Invalid ID or variant data",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
@ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
@ApiResponse(responseCode = "403", description = "Admin role required",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
@ApiResponse(responseCode = "404", description = "Product or variant not found",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
public class ProductVariantController {

    private final ProductVariantService variantService;

    public ProductVariantController(ProductVariantService variantService) {
        this.variantService = variantService;
    }

    @GetMapping("/products/{productId}/variants")
    @Operation(summary = "List active and inactive variants of a product")
    @ApiResponse(responseCode = "200", description = "Variants listed")
    public List<VariantResponseDTO> list(@PathVariable @Positive Long productId) {
        return variantService.list(productId);
    }

    @PostMapping("/products/{productId}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an active variant for a product")
    @ApiResponse(responseCode = "201", description = "Variant created")
    @ApiResponse(responseCode = "409", description = "Size and flavor already exist for this product",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public VariantResponseDTO create(@PathVariable @Positive Long productId,
                                     @Valid @RequestBody VariantRequestDTO request) {
        return variantService.create(productId, request);
    }

    @PutMapping("/variants/{id}")
    @Operation(summary = "Update a variant's size, flavor and price")
    @ApiResponse(responseCode = "200", description = "Variant updated")
    @ApiResponse(responseCode = "409", description = "Size and flavor already exist for this product",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public VariantResponseDTO update(@PathVariable @Positive Long id, @Valid @RequestBody VariantRequestDTO request) {
        return variantService.update(id, request);
    }

    @PatchMapping("/variants/{id}/status")
    @Operation(summary = "Activate or deactivate a variant")
    @ApiResponse(responseCode = "200", description = "Variant status updated")
    public VariantResponseDTO updateStatus(@PathVariable @Positive Long id,
                                           @Valid @RequestBody ActiveStatusRequestDTO request) {
        return variantService.updateStatus(id, request.getActive());
    }
}
