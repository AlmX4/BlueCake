package com.bluecake.service;

import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.ingredient.IngredientRequestDTO;
import com.bluecake.dto.ingredient.IngredientResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.IngredientMovementRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.RecipeDetailRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Business service for managing ingredients and enforcing stock and unit-of-measure rules.
 */
@Service
public class IngredientService {

    private final IngredientRepository ingredientRepository;
    private final RecipeDetailRepository recipeDetailRepository;
    private final IngredientMovementRepository ingredientMovementRepository;

    public IngredientService(
            IngredientRepository ingredientRepository,
            RecipeDetailRepository recipeDetailRepository,
            IngredientMovementRepository ingredientMovementRepository) {
        this.ingredientRepository = ingredientRepository;
        this.recipeDetailRepository = recipeDetailRepository;
        this.ingredientMovementRepository = ingredientMovementRepository;
    }

    @Transactional(readOnly = true)
    public List<IngredientResponseDTO> getAll() {
        return ingredientRepository.findAllByOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public IngredientResponseDTO getById(Long id) {
        return toResponse(findByIdOrThrow(id));
    }

    @Transactional
    public IngredientResponseDTO create(IngredientRequestDTO request) {
        String normalizedName = request.getName().trim();
        if (ingredientRepository.existsByNameIgnoreCase(normalizedName)) {
            throw new ConflictException("Ingredient name already exists");
        }

        Ingredient ingredient = new Ingredient();
        ingredient.setName(normalizedName);
        ingredient.setUnitOfMeasure(request.getUnitOfMeasure());
        // Initial stock is always zero and can only change via inventory movements (RN-026, RN-083).
        ingredient.setStock(0.0);
        ingredient.setActive(true);

        try {
            return toResponse(ingredientRepository.saveAndFlush(ingredient));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Ingredient name already exists", ex);
        }
    }

    @Transactional
    public IngredientResponseDTO update(Long id, IngredientRequestDTO request) {
        Ingredient ingredient = ingredientRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ingredient not found"));
        String normalizedName = request.getName().trim();

        if (ingredientRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, id)) {
            throw new ConflictException("Ingredient name already exists");
        }

        boolean unitChanged = !ingredient.getUnitOfMeasure().equals(request.getUnitOfMeasure());
        if (unitChanged && hasRecipesOrMovements(id)) {
            throw new ConflictException(
                    "Cannot change unit of measure for an ingredient with recipes or movement history");
        }

        try {
            if (unitChanged) {
                int updated = ingredientRepository.updateDetailsIfNoHistory(
                        id, normalizedName, request.getUnitOfMeasure());
                if (updated == 0) {
                    throw new ConflictException(
                            "Cannot change unit of measure for an ingredient with recipes or movement history");
                }
            } else {
                ingredientRepository.updateName(id, normalizedName);
            }
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Ingredient name already exists", ex);
        }

        return toResponse(findByIdOrThrow(id));
    }

    @Transactional
    public IngredientResponseDTO updateStatus(Long id, ActiveStatusRequestDTO request) {
        findByIdOrThrow(id);
        ingredientRepository.updateActiveStatus(id, request.getActive());
        return toResponse(findByIdOrThrow(id));
    }

    private Ingredient findByIdOrThrow(Long id) {
        return ingredientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ingredient not found"));
    }

    private boolean hasRecipesOrMovements(Long ingredientId) {
        return recipeDetailRepository.existsByIngredientId(ingredientId)
                || ingredientMovementRepository.existsByIngredientId(ingredientId);
    }

    private IngredientResponseDTO toResponse(Ingredient ingredient) {
        return new IngredientResponseDTO(
                ingredient.getId(),
                ingredient.getName(),
                ingredient.getUnitOfMeasure(),
                ingredient.getStock(),
                ingredient.getActive()
        );
    }
}
