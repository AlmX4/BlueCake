package com.bluecake.repository;

import com.bluecake.entity.IngredientMovement;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * JPA repository for {@link IngredientMovement} queries.
 */
public interface IngredientMovementRepository extends JpaRepository<IngredientMovement, Long> {

    boolean existsByIngredientId(Long ingredientId);

    @EntityGraph(attributePaths = {"ingredient", "order"})
    List<IngredientMovement> findAllByOrderByCreatedAtDescIdDesc();

    List<IngredientMovement> findByOrderIdAndTypeAndReason(Long orderId, MovementType type,
                                                           IngredientMovementReason reason);
}
