package com.bluecake.service;

import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.dto.recipe.RecipeDetailResponseDTO;
import com.bluecake.dto.recipe.RecipeQuantityRequestDTO;
import com.bluecake.dto.recipe.RecipeResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.RecipeDetail;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.repository.RecipeDetailRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Business service for configuring the recipe of a product variant.
 *
 * <p>A recipe belongs to exactly one variant, stores ingredient quantities in the ingredient's
 * unit and never modifies ingredient stock or movement history.</p>
 */
@Service
public class RecipeService {

    private static final int QUANTITY_SCALE = 3;
    private static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_UP;
    private static final String DUPLICATE_INGREDIENT =
            "Ingredient already exists in the recipe";

    private final RecipeDetailRepository recipeDetailRepository;
    private final ProductVariantRepository productVariantRepository;
    private final IngredientRepository ingredientRepository;

    public RecipeService(
            RecipeDetailRepository recipeDetailRepository,
            ProductVariantRepository productVariantRepository,
            IngredientRepository ingredientRepository) {
        this.recipeDetailRepository = recipeDetailRepository;
        this.productVariantRepository = productVariantRepository;
        this.ingredientRepository = ingredientRepository;
    }

    @Transactional(readOnly = true)
    public RecipeResponseDTO getByVariant(Long variantId) {
        if (!productVariantRepository.existsById(variantId)) {
            throw new ResourceNotFoundException("Variant not found");
        }

        List<RecipeDetailResponseDTO> ingredients = recipeDetailRepository
                .findByProductVariantIdOrderByIdAsc(variantId).stream()
                .map(this::toResponse)
                .toList();

        return new RecipeResponseDTO(variantId, ingredients);
    }

    @Transactional
    public RecipeDetailResponseDTO addIngredient(Long variantId, RecipeDetailRequestDTO request) {
        if (request == null || request.ingredientId() == null || request.ingredientId() <= 0) {
            throw new BadRequestException("Ingredient id is required and must be positive");
        }

        ProductVariant variant = productVariantRepository.findById(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));
        // Lock the ingredient before reading its unit so a concurrent unit change cannot
        // invalidate the quantity validation. The lock is held until the detail is saved.
        Ingredient ingredient = ingredientRepository.findByIdForUpdate(request.ingredientId())
                .orElseThrow(() -> new ResourceNotFoundException("Ingredient not found"));

        BigDecimal quantity = normalizeQuantity(request.quantity(), ingredient.getUnitOfMeasure());

        if (recipeDetailRepository.existsByProductVariantIdAndIngredientId(
                variantId, ingredient.getId())) {
            throw new ConflictException(DUPLICATE_INGREDIENT);
        }

        RecipeDetail detail = new RecipeDetail();
        detail.setIngredient(ingredient);
        detail.setQuantity(quantity.doubleValue());
        variant.addRecipeDetail(detail);

        try {
            return toResponse(recipeDetailRepository.saveAndFlush(detail));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(DUPLICATE_INGREDIENT, ex);
        }
    }

    @Transactional
    public RecipeDetailResponseDTO updateQuantity(Long detailId, RecipeQuantityRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Quantity is required");
        }

        RecipeDetail detail = recipeDetailRepository.findById(detailId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe detail not found"));
        BigDecimal quantity = normalizeQuantity(
                request.quantity(), detail.getIngredient().getUnitOfMeasure());

        detail.setQuantity(quantity.doubleValue());
        return toResponse(recipeDetailRepository.saveAndFlush(detail));
    }

    @Transactional
    public void remove(Long detailId) {
        RecipeDetail detail = recipeDetailRepository.findById(detailId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe detail not found"));
        recipeDetailRepository.delete(detail);
    }

    private BigDecimal normalizeQuantity(Double value, UnitOfMeasure unitOfMeasure) {
        if (value == null) {
            throw new BadRequestException("Quantity is required");
        }
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new BadRequestException("Quantity must be a finite positive number");
        }

        BigDecimal decimal = BigDecimal.valueOf(value);
        if (decimal.stripTrailingZeros().scale() > QUANTITY_SCALE) {
            throw new BadRequestException("Quantity must not have more than 3 decimal places");
        }

        BigDecimal normalized = decimal.setScale(QUANTITY_SCALE, ROUNDING_MODE);
        if (normalized.signum() <= 0) {
            throw new BadRequestException("Quantity must be greater than zero");
        }
        if (unitOfMeasure == UnitOfMeasure.UNIT
                && normalized.stripTrailingZeros().scale() > 0) {
            throw new BadRequestException(
                    "Quantity must be a whole number for ingredients measured in units");
        }
        return normalized;
    }

    private RecipeDetailResponseDTO toResponse(RecipeDetail detail) {
        Ingredient ingredient = detail.getIngredient();
        return new RecipeDetailResponseDTO(
                detail.getId(),
                ingredient.getId(),
                ingredient.getName(),
                ingredient.getUnitOfMeasure(),
                detail.getQuantity());
    }
}
