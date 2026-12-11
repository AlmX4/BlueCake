package com.bluecake.repository;

import com.bluecake.entity.RecipeDetail;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * JPA repository for {@link RecipeDetail} queries.
 */
public interface RecipeDetailRepository extends JpaRepository<RecipeDetail, Long> {

    boolean existsByIngredientId(Long ingredientId);
}
