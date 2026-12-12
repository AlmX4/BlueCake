package com.bluecake.controller;

import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.product.ProductRequestDTO;
import com.bluecake.dto.product.ProductResponseDTO;
import com.bluecake.service.ProductService;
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
@RequestMapping("/api/admin/products")
@Tag(name = "Products")
@ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
@ApiResponse(responseCode = "403", description = "Admin role required",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "List active and inactive products")
    @ApiResponse(responseCode = "200", description = "Products listed")
    public List<ProductResponseDTO> list() {
        return productService.list();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a product for administration")
    @ApiResponse(responseCode = "200", description = "Product found")
    @ApiResponse(responseCode = "400", description = "Invalid product ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Product not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductResponseDTO get(@PathVariable @Positive Long id) {
        return productService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an active product")
    @ApiResponse(responseCode = "201", description = "Product created")
    @ApiResponse(responseCode = "400", description = "Invalid product data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Category not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductResponseDTO create(@Valid @RequestBody ProductRequestDTO request) {
        return productService.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update product details")
    @ApiResponse(responseCode = "200", description = "Product updated")
    @ApiResponse(responseCode = "400", description = "Invalid product ID or data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Product or category not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductResponseDTO update(@PathVariable @Positive Long id, @Valid @RequestBody ProductRequestDTO request) {
        return productService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Activate or deactivate a product")
    @ApiResponse(responseCode = "200", description = "Product status updated")
    @ApiResponse(responseCode = "400", description = "Invalid product ID or status",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Product not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductResponseDTO updateStatus(@PathVariable @Positive Long id,
                                           @Valid @RequestBody ActiveStatusRequestDTO request) {
        return productService.updateStatus(id, request.getActive());
    }
}
