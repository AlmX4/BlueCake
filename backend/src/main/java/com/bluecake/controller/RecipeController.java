package com.bluecake.controller;

import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.dto.recipe.RecipeDetailResponseDTO;
import com.bluecake.dto.recipe.RecipeQuantityRequestDTO;
import com.bluecake.dto.recipe.RecipeResponseDTO;
import com.bluecake.service.RecipeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administrative REST controller for configuring product variant recipes.
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Recipes", description = "Administrative recipe configuration endpoints")
@ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
@ApiResponse(responseCode = "403", description = "Admin role required",
        content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
public class RecipeController {

    private final RecipeService recipeService;

    public RecipeController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @GetMapping("/variants/{variantId}/recipe")
    @Operation(summary = "Get the recipe of a product variant",
            description = "Returns the configured ingredients, or an empty list when the recipe is empty.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Recipe retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid variant ID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Variant not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public RecipeResponseDTO get(@PathVariable @Positive Long variantId) {
        return recipeService.getByVariant(variantId);
    }

    @PostMapping("/variants/{variantId}/recipe")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an ingredient to a product variant's recipe")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Recipe detail created"),
            @ApiResponse(responseCode = "400", description = "Invalid ingredient or quantity",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Variant or ingredient not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "409", description = "Ingredient already exists in the recipe",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public RecipeDetailResponseDTO addIngredient(
            @PathVariable @Positive Long variantId,
            @Valid @RequestBody RecipeDetailRequestDTO request) {
        return recipeService.addIngredient(variantId, request);
    }

    @PutMapping("/recipe-details/{id}")
    @Operation(summary = "Update the quantity of a recipe detail")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Recipe detail updated"),
            @ApiResponse(responseCode = "400", description = "Invalid recipe detail ID or quantity",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Recipe detail not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public RecipeDetailResponseDTO updateQuantity(
            @PathVariable @Positive Long id,
            @Valid @RequestBody RecipeQuantityRequestDTO request) {
        return recipeService.updateQuantity(id, request);
    }

    @DeleteMapping("/recipe-details/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove an ingredient from a recipe")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Recipe detail removed", content = @Content),
            @ApiResponse(responseCode = "400", description = "Invalid recipe detail ID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Recipe detail not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    public void remove(@PathVariable @Positive Long id) {
        recipeService.remove(id);
    }
}
