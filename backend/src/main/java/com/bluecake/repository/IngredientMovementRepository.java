package com.bluecake.repository;

import com.bluecake.entity.IngredientMovement;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * JPA repository for {@link IngredientMovement} queries.
 */
public interface IngredientMovementRepository extends JpaRepository<IngredientMovement, Long> {

    boolean existsByIngredientId(Long ingredientId);
}
