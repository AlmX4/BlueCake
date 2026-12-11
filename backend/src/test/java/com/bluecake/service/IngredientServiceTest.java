package com.bluecake.service;

import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.ingredient.IngredientRequestDTO;
import com.bluecake.dto.ingredient.IngredientResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.IngredientMovementRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.RecipeDetailRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngredientServiceTest {

    @Mock
    private IngredientRepository ingredientRepository;

    @Mock
    private RecipeDetailRepository recipeDetailRepository;

    @Mock
    private IngredientMovementRepository ingredientMovementRepository;

    @InjectMocks
    private IngredientService ingredientService;

    @Test
    void getAllShouldReturnOrderedIngredients() {
        Ingredient flour = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 500.0, true);
        Ingredient sugar = buildIngredient(2L, "Azúcar", UnitOfMeasure.GRAM, 0.0, false);
        when(ingredientRepository.findAllByOrderByNameAsc()).thenReturn(List.of(sugar, flour));

        List<IngredientResponseDTO> result = ingredientService.getAll();

        assertEquals(2, result.size());
        assertEquals("Azúcar", result.get(0).getName());
        assertEquals("Harina", result.get(1).getName());
    }

    @Test
    void getByIdShouldThrowNotFoundWhenMissing() {
        when(ingredientRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> ingredientService.getById(99L));
    }

    @Test
    void createShouldTrimNameForceZeroStockAndActiveTrue() {
        IngredientRequestDTO request = new IngredientRequestDTO("  Cacao en polvo  ", UnitOfMeasure.GRAM);
        when(ingredientRepository.existsByNameIgnoreCase("Cacao en polvo")).thenReturn(false);
        when(ingredientRepository.saveAndFlush(any(Ingredient.class))).thenAnswer(invocation -> {
            Ingredient saved = invocation.getArgument(0);
            return buildIngredient(10L, saved.getName(), saved.getUnitOfMeasure(), saved.getStock(), saved.getActive());
        });

        IngredientResponseDTO response = ingredientService.create(request);

        ArgumentCaptor<Ingredient> captor = ArgumentCaptor.forClass(Ingredient.class);
        verify(ingredientRepository).saveAndFlush(captor.capture());
        assertEquals("Cacao en polvo", captor.getValue().getName());
        assertEquals(0.0, captor.getValue().getStock());
        assertTrue(captor.getValue().getActive());
        assertEquals(10L, response.getId());
        assertEquals(0.0, response.getStock());
    }

    @Test
    void createShouldThrowConflictWhenNameAlreadyExists() {
        when(ingredientRepository.existsByNameIgnoreCase("Harina")).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> ingredientService.create(new IngredientRequestDTO("Harina", UnitOfMeasure.GRAM)));
        verify(ingredientRepository, never()).saveAndFlush(any());
    }

    @Test
    void createShouldTranslateUniqueConstraintViolationToConflictException() {
        when(ingredientRepository.existsByNameIgnoreCase("Harina")).thenReturn(false);
        when(ingredientRepository.saveAndFlush(any(Ingredient.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry"));

        assertThrows(ConflictException.class,
                () -> ingredientService.create(new IngredientRequestDTO("Harina", UnitOfMeasure.GRAM)));
    }

    @Test
    void updateShouldAllowChangingUnitWhenNoRecipesOrMovementsExist() {
        Ingredient existing = buildIngredient(1L, "Leche", UnitOfMeasure.GRAM, 5000.0, true);
        Ingredient refreshed = buildIngredient(1L, "Leche entera", UnitOfMeasure.MILLILITER, 5001.0, true);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(ingredientRepository.findById(1L)).thenReturn(Optional.of(refreshed));
        when(ingredientRepository.existsByNameIgnoreCaseAndIdNot("Leche entera", 1L)).thenReturn(false);
        when(recipeDetailRepository.existsByIngredientId(1L)).thenReturn(false);
        when(ingredientMovementRepository.existsByIngredientId(1L)).thenReturn(false);
        when(ingredientRepository.updateDetailsIfNoHistory(1L, "Leche entera", UnitOfMeasure.MILLILITER))
                .thenReturn(1);

        IngredientResponseDTO updated = ingredientService.update(
                1L, new IngredientRequestDTO("  Leche entera ", UnitOfMeasure.MILLILITER));

        verify(ingredientRepository).updateDetailsIfNoHistory(1L, "Leche entera", UnitOfMeasure.MILLILITER);
        verify(ingredientRepository, never()).save(any());
        verify(ingredientRepository, never()).saveAndFlush(any());
        assertEquals("Leche entera", updated.getName());
        assertEquals(UnitOfMeasure.MILLILITER, updated.getUnitOfMeasure());
        assertEquals(5001.0, updated.getStock());
    }

    @Test
    void updateShouldThrowConflictWhenAtomicConditionalUpdateAffectsZeroRows() {
        Ingredient existing = buildIngredient(1L, "Leche", UnitOfMeasure.GRAM, 0.0, true);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(ingredientRepository.existsByNameIgnoreCaseAndIdNot("Leche", 1L)).thenReturn(false);
        when(recipeDetailRepository.existsByIngredientId(1L)).thenReturn(false);
        when(ingredientMovementRepository.existsByIngredientId(1L)).thenReturn(false);
        when(ingredientRepository.updateDetailsIfNoHistory(1L, "Leche", UnitOfMeasure.MILLILITER))
                .thenReturn(0);

        assertThrows(ConflictException.class,
                () -> ingredientService.update(1L, new IngredientRequestDTO("Leche", UnitOfMeasure.MILLILITER)));
    }

    @Test
    void updateShouldTranslateUniqueConstraintViolationToConflictException() {
        Ingredient existing = buildIngredient(1L, "Leche", UnitOfMeasure.GRAM, 0.0, true);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(ingredientRepository.existsByNameIgnoreCaseAndIdNot("Azúcar", 1L)).thenReturn(false);
        when(ingredientRepository.updateName(1L, "Azúcar"))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry"));

        assertThrows(ConflictException.class,
                () -> ingredientService.update(1L, new IngredientRequestDTO("Azúcar", UnitOfMeasure.GRAM)));
    }

    @Test
    void updateShouldRejectUnitChangeWhenIngredientIsUsedInRecipe() {
        Ingredient existing = buildIngredient(1L, "Huevo", UnitOfMeasure.UNIT, 12.0, true);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(ingredientRepository.existsByNameIgnoreCaseAndIdNot("Huevo", 1L)).thenReturn(false);
        when(recipeDetailRepository.existsByIngredientId(1L)).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> ingredientService.update(1L, new IngredientRequestDTO("Huevo", UnitOfMeasure.GRAM)));
        verify(ingredientRepository, never()).updateDetailsIfNoHistory(any(), any(), any());
    }

    @Test
    void updateShouldRejectUnitChangeWhenIngredientHasMovements() {
        Ingredient existing = buildIngredient(1L, "Azúcar", UnitOfMeasure.GRAM, 1000.0, true);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(ingredientRepository.existsByNameIgnoreCaseAndIdNot("Azúcar", 1L)).thenReturn(false);
        when(recipeDetailRepository.existsByIngredientId(1L)).thenReturn(false);
        when(ingredientMovementRepository.existsByIngredientId(1L)).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> ingredientService.update(1L, new IngredientRequestDTO("Azúcar", UnitOfMeasure.UNIT)));
        verify(ingredientRepository, never()).updateDetailsIfNoHistory(any(), any(), any());
    }

    @Test
    void updateShouldAllowNameEditWithoutChangingUnitEvenWithHistory() {
        Ingredient existing = buildIngredient(1L, "Azúcar", UnitOfMeasure.GRAM, 1000.0, true);
        Ingredient refreshed = buildIngredient(1L, "Azúcar blanca", UnitOfMeasure.GRAM, 1000.0, true);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(ingredientRepository.findById(1L)).thenReturn(Optional.of(refreshed));
        when(ingredientRepository.existsByNameIgnoreCaseAndIdNot("Azúcar blanca", 1L)).thenReturn(false);
        when(ingredientRepository.updateName(1L, "Azúcar blanca")).thenReturn(1);

        IngredientResponseDTO updated = ingredientService.update(
                1L, new IngredientRequestDTO("Azúcar blanca", UnitOfMeasure.GRAM));

        verify(ingredientRepository).updateName(1L, "Azúcar blanca");
        assertEquals("Azúcar blanca", updated.getName());
        assertEquals(1000.0, updated.getStock());
    }

    @Test
    void updateStatusShouldOnlyUpdateActivePreservingConcurrentStock() {
        Ingredient existing = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 5000.0, true);
        Ingredient refreshed = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 5001.0, false);
        when(ingredientRepository.findById(1L)).thenReturn(Optional.of(existing), Optional.of(refreshed));
        when(ingredientRepository.updateActiveStatus(1L, false)).thenReturn(1);

        IngredientResponseDTO updated = ingredientService.updateStatus(1L, new ActiveStatusRequestDTO(false));

        verify(ingredientRepository).updateActiveStatus(1L, false);
        verify(ingredientRepository, never()).save(any());
        verify(ingredientRepository, never()).saveAndFlush(any());
        assertFalse(updated.getActive());
        assertEquals(5001.0, updated.getStock());
    }

    private Ingredient buildIngredient(
            Long id, String name, UnitOfMeasure unit, Double stock, Boolean active) {
        Ingredient ingredient = new Ingredient();
        try {
            var field = Ingredient.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(ingredient, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        ingredient.setName(name);
        ingredient.setUnitOfMeasure(unit);
        ingredient.setStock(stock);
        ingredient.setActive(active);
        return ingredient;
    }
}
