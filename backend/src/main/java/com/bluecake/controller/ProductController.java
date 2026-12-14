package com.bluecake.controller;

import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.product.ProductDetailResponseDTO;
import com.bluecake.dto.product.ProductRequestDTO;
import com.bluecake.dto.product.ProductResponseDTO;
import com.bluecake.dto.product.ProductSummaryResponseDTO;
import com.bluecake.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/products")
    @SecurityRequirements
    @Operation(summary = "List active catalog products by category and name")
    @ApiResponse(responseCode = "200", description = "Matching catalog products")
    @ApiResponse(responseCode = "400", description = "Invalid category filter",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public List<ProductSummaryResponseDTO> listCatalog(@RequestParam(required = false) @Positive Long categoryId,
                                                       @RequestParam(required = false) String name) {
        return productService.listCatalog(categoryId, name);
    }

    @GetMapping("/products/{id}")
    @SecurityRequirements
    @Operation(summary = "Get an active product with its active variants and availability")
    @ApiResponse(responseCode = "200", description = "Public product details")
    @ApiResponse(responseCode = "400", description = "Invalid product ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Product not found or inactive",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductDetailResponseDTO getPublicDetail(@PathVariable @Positive Long id) {
        return productService.getPublicDetail(id);
    }

    @GetMapping("/admin/products")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Admin role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @Operation(summary = "List active and inactive products")
    @ApiResponse(responseCode = "200", description = "Products listed")
    public List<ProductResponseDTO> list() {
        return productService.list();
    }

    @GetMapping("/admin/products/{id}")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Admin role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @Operation(summary = "Get a product for administration")
    @ApiResponse(responseCode = "200", description = "Product found")
    @ApiResponse(responseCode = "400", description = "Invalid product ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Product not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductResponseDTO get(@PathVariable @Positive Long id) {
        return productService.get(id);
    }

    @PostMapping("/admin/products")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Admin role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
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

    @PutMapping("/admin/products/{id}")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Admin role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @Operation(summary = "Update product details")
    @ApiResponse(responseCode = "200", description = "Product updated")
    @ApiResponse(responseCode = "400", description = "Invalid product ID or data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Product or category not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ProductResponseDTO update(@PathVariable @Positive Long id, @Valid @RequestBody ProductRequestDTO request) {
        return productService.update(id, request);
    }

    @PatchMapping("/admin/products/{id}/status")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Admin role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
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
