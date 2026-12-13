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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecipeServiceTest {

    @Mock
    private RecipeDetailRepository recipeDetailRepository;

    @Mock
    private ProductVariantRepository productVariantRepository;

    @Mock
    private IngredientRepository ingredientRepository;

    @InjectMocks
    private RecipeService recipeService;

    @BeforeEach
    void stubRecipeDetailPersistence() {
        lenient().when(recipeDetailRepository.saveAndFlush(any(RecipeDetail.class)))
                .thenAnswer(invocation -> {
                    RecipeDetail detail = invocation.getArgument(0);
                    ReflectionTestUtils.setField(detail, "id", 99L);
                    return detail;
                });
    }

    @Test
    void getByVariantShouldReturnMappedIngredients() {
        Ingredient ingredient = buildIngredient(2L, "Harina", UnitOfMeasure.GRAM, 5000.0);
        RecipeDetail detail = buildDetail(10L, ingredient, 125.5);
        when(productVariantRepository.existsById(1L)).thenReturn(true);
        when(recipeDetailRepository.findByProductVariantIdOrderByIdAsc(1L)).thenReturn(List.of(detail));

        RecipeResponseDTO response = recipeService.getByVariant(1L);

        assertEquals(1L, response.variantId());
        assertEquals(1, response.ingredients().size());
        RecipeDetailResponseDTO ingredientResponse = response.ingredients().get(0);
        assertEquals(10L, ingredientResponse.id());
        assertEquals(2L, ingredientResponse.ingredientId());
        assertEquals("Harina", ingredientResponse.ingredientName());
        assertEquals(UnitOfMeasure.GRAM, ingredientResponse.unitOfMeasure());
        assertEquals(125.5, ingredientResponse.quantity());
    }

    @Test
    void getByVariantShouldReturnEmptyListWhenRecipeIsEmpty() {
        when(productVariantRepository.existsById(1L)).thenReturn(true);
        when(recipeDetailRepository.findByProductVariantIdOrderByIdAsc(1L)).thenReturn(List.of());

        RecipeResponseDTO response = recipeService.getByVariant(1L);

        assertEquals(1L, response.variantId());
        assertTrue(response.ingredients().isEmpty());
    }

    @Test
    void getByVariantShouldThrowNotFoundWhenVariantDoesNotExist() {
        when(productVariantRepository.existsById(99L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> recipeService.getByVariant(99L));
        verifyNoInteractions(recipeDetailRepository);
    }

    @Test
    void addIngredientShouldPersistNormalizedQuantityAndNotChangeStock() {
        ProductVariant variant = buildVariant(1L);
        Ingredient ingredient = buildIngredient(2L, "Harina", UnitOfMeasure.GRAM, 5000.0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));
        when(ingredientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(ingredient));
        when(recipeDetailRepository.existsByProductVariantIdAndIngredientId(1L, 2L)).thenReturn(false);

        RecipeDetailResponseDTO response = recipeService.addIngredient(
                1L, new RecipeDetailRequestDTO(2L, 125.5));

        assertEquals(99L, response.id());
        assertEquals(2L, response.ingredientId());
        assertEquals("Harina", response.ingredientName());
        assertEquals(UnitOfMeasure.GRAM, response.unitOfMeasure());
        assertEquals(125.5, response.quantity());
        assertEquals(5000.0, ingredient.getStock());

        ArgumentCaptor<RecipeDetail> captor = ArgumentCaptor.forClass(RecipeDetail.class);
        verify(recipeDetailRepository).saveAndFlush(captor.capture());
        RecipeDetail saved = captor.getValue();
        assertSame(variant, saved.getProductVariant());
        assertSame(ingredient, saved.getIngredient());
        assertEquals(125.5, saved.getQuantity());
        verify(ingredientRepository).findByIdForUpdate(2L);
        verify(ingredientRepository, never()).save(any());
    }

    @Test
    void addIngredientShouldRejectDuplicateBeforePersisting() {
        ProductVariant variant = buildVariant(1L);
        Ingredient ingredient = buildIngredient(2L, "Harina", UnitOfMeasure.GRAM, 5000.0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));
        when(ingredientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(ingredient));
        when(recipeDetailRepository.existsByProductVariantIdAndIngredientId(1L, 2L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> recipeService.addIngredient(
                1L, new RecipeDetailRequestDTO(2L, 125.5)));

        verify(recipeDetailRepository, never()).saveAndFlush(any());
    }

    @Test
    void addIngredientShouldThrowNotFoundWhenVariantDoesNotExist() {
        when(productVariantRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> recipeService.addIngredient(
                99L, new RecipeDetailRequestDTO(2L, 125.5)));

        verifyNoInteractions(ingredientRepository);
        verify(recipeDetailRepository, never()).saveAndFlush(any());
    }

    @Test
    void addIngredientShouldThrowNotFoundWhenIngredientDoesNotExist() {
        ProductVariant variant = buildVariant(1L);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));
        when(ingredientRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> recipeService.addIngredient(
                1L, new RecipeDetailRequestDTO(99L, 125.5)));

        verify(recipeDetailRepository, never()).saveAndFlush(any());
    }

    @Test
    void addIngredientShouldRejectInvalidQuantities() {
        ProductVariant variant = buildVariant(1L);
        Ingredient ingredient = buildIngredient(2L, "Harina", UnitOfMeasure.GRAM, 5000.0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));
        when(ingredientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(ingredient));

        Double[] invalidQuantities = {
                null, 0.0, -1.0, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                1.0005, 0.0004
        };

        for (Double quantity : invalidQuantities) {
            assertThrows(BadRequestException.class, () -> recipeService.addIngredient(
                            1L, new RecipeDetailRequestDTO(2L, quantity)),
                    "Quantity " + quantity + " should be rejected");
        }

        verify(recipeDetailRepository, never()).saveAndFlush(any());
    }

    @Test
    void addIngredientShouldRejectFractionalQuantityForUnitIngredient() {
        ProductVariant variant = buildVariant(1L);
        Ingredient ingredient = buildIngredient(2L, "Huevo", UnitOfMeasure.UNIT, 12.0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));
        when(ingredientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(ingredient));

        assertThrows(BadRequestException.class, () -> recipeService.addIngredient(
                1L, new RecipeDetailRequestDTO(2L, 2.5)));

        assertEquals(12.0, ingredient.getStock());
        verify(recipeDetailRepository, never()).saveAndFlush(any());
    }

    @Test
    void addIngredientShouldAcceptWholeQuantityForUnitIngredient() {
        ProductVariant variant = buildVariant(1L);
        Ingredient ingredient = buildIngredient(2L, "Huevo", UnitOfMeasure.UNIT, 12.0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));
        when(ingredientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(ingredient));
        when(recipeDetailRepository.existsByProductVariantIdAndIngredientId(1L, 2L)).thenReturn(false);

        RecipeDetailResponseDTO response = recipeService.addIngredient(
                1L, new RecipeDetailRequestDTO(2L, 3.0));

        assertEquals(3.0, response.quantity());
        assertEquals(12.0, ingredient.getStock());
    }

    @Test
    void updateQuantityShouldChangeOnlyQuantity() {
        Ingredient ingredient = buildIngredient(2L, "Leche", UnitOfMeasure.MILLILITER, 1000.0);
        RecipeDetail detail = buildDetail(10L, ingredient, 100.0);
        when(recipeDetailRepository.findById(10L)).thenReturn(Optional.of(detail));

        RecipeDetailResponseDTO response = recipeService.updateQuantity(
                10L, new RecipeQuantityRequestDTO(250.75));

        assertEquals(250.75, response.quantity());
        assertEquals(250.75, detail.getQuantity());
        assertEquals(1000.0, ingredient.getStock());
        verify(recipeDetailRepository).saveAndFlush(detail);
    }

    @Test
    void updateQuantityShouldThrowNotFoundWhenDetailDoesNotExist() {
        when(recipeDetailRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> recipeService.updateQuantity(99L, new RecipeQuantityRequestDTO(10.0)));
    }

    @Test
    void updateQuantityShouldRejectInvalidQuantity() {
        Ingredient ingredient = buildIngredient(2L, "Leche", UnitOfMeasure.MILLILITER, 1000.0);
        RecipeDetail detail = buildDetail(10L, ingredient, 100.0);
        when(recipeDetailRepository.findById(10L)).thenReturn(Optional.of(detail));

        assertThrows(BadRequestException.class,
                () -> recipeService.updateQuantity(10L, new RecipeQuantityRequestDTO(0.0)));

        assertEquals(100.0, detail.getQuantity());
        verify(recipeDetailRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateQuantityShouldRejectFractionalQuantityForUnitIngredient() {
        Ingredient ingredient = buildIngredient(2L, "Huevo", UnitOfMeasure.UNIT, 12.0);
        RecipeDetail detail = buildDetail(10L, ingredient, 3.0);
        when(recipeDetailRepository.findById(10L)).thenReturn(Optional.of(detail));

        assertThrows(BadRequestException.class,
                () -> recipeService.updateQuantity(10L, new RecipeQuantityRequestDTO(1.5)));

        assertEquals(3.0, detail.getQuantity());
    }

    @Test
    void removeShouldDeleteRecipeDetail() {
        Ingredient ingredient = buildIngredient(2L, "Leche", UnitOfMeasure.MILLILITER, 1000.0);
        RecipeDetail detail = buildDetail(10L, ingredient, 100.0);
        when(recipeDetailRepository.findById(10L)).thenReturn(Optional.of(detail));

        recipeService.remove(10L);

        verify(recipeDetailRepository).delete(detail);
    }

    @Test
    void removeShouldThrowNotFoundWhenDetailDoesNotExist() {
        when(recipeDetailRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> recipeService.remove(99L));
        verify(recipeDetailRepository, never()).delete(any());
    }

    @Test
    void emptyRecipeShouldBeReturnedWithoutValidationError() {
        when(productVariantRepository.existsById(1L)).thenReturn(true);
        when(recipeDetailRepository.findByProductVariantIdOrderByIdAsc(1L)).thenReturn(List.of());

        RecipeResponseDTO response = recipeService.getByVariant(1L);

        assertFalse(response.ingredients().iterator().hasNext());
    }

    private ProductVariant buildVariant(Long id) {
        ProductVariant variant = new ProductVariant();
        ReflectionTestUtils.setField(variant, "id", id);
        return variant;
    }

    private Ingredient buildIngredient(Long id, String name, UnitOfMeasure unit, Double stock) {
        Ingredient ingredient = new Ingredient();
        ReflectionTestUtils.setField(ingredient, "id", id);
        ingredient.setName(name);
        ingredient.setUnitOfMeasure(unit);
        ingredient.setStock(stock);
        ingredient.setActive(true);
        return ingredient;
    }

    private RecipeDetail buildDetail(Long id, Ingredient ingredient, Double quantity) {
        RecipeDetail detail = new RecipeDetail();
        ReflectionTestUtils.setField(detail, "id", id);
        detail.setIngredient(ingredient);
        detail.setQuantity(quantity);
        return detail;
    }
}
