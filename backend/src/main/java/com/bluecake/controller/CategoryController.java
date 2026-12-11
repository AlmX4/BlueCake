package com.bluecake.controller;

import com.bluecake.dto.category.CategoryRequestDTO;
import com.bluecake.dto.category.CategoryResponseDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.service.CategoryService;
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
@Tag(name = "Categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping("/categories")
    @SecurityRequirements
    @Operation(summary = "List categories")
    @ApiResponse(responseCode = "200", description = "Categories listed")
    public List<CategoryResponseDTO> list() {
        return categoryService.list();
    }

    @GetMapping("/admin/categories/{id}")
    @Operation(summary = "Get a category for administration")
    @ApiResponse(responseCode = "200", description = "Category found")
    @ApiResponse(responseCode = "400", description = "Invalid category ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Category not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CategoryResponseDTO get(@PathVariable @Positive Long id) {
        return categoryService.get(id);
    }

    @PostMapping("/admin/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a category")
    @ApiResponse(responseCode = "201", description = "Category created")
    @ApiResponse(responseCode = "400", description = "Invalid category data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Category name already in use",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CategoryResponseDTO create(@Valid @RequestBody CategoryRequestDTO request) {
        return categoryService.create(request);
    }

    @PutMapping("/admin/categories/{id}")
    @Operation(summary = "Update a category")
    @ApiResponse(responseCode = "200", description = "Category updated")
    @ApiResponse(responseCode = "400", description = "Invalid category ID or data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Category not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Category name already in use",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public CategoryResponseDTO update(@PathVariable @Positive Long id,
                                      @Valid @RequestBody CategoryRequestDTO request) {
        return categoryService.update(id, request);
    }

    @DeleteMapping("/admin/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a category without associated products")
    @ApiResponse(responseCode = "204", description = "Category deleted", content = @Content)
    @ApiResponse(responseCode = "400", description = "Invalid category ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Category not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "409", description = "Category has associated products",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public void delete(@PathVariable @Positive Long id) {
        categoryService.delete(id);
    }
}
