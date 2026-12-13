package com.bluecake.repository;

import com.bluecake.entity.RecipeDetail;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * JPA repository for {@link RecipeDetail} queries.
 */
public interface RecipeDetailRepository extends JpaRepository<RecipeDetail, Long> {

    boolean existsByIngredientId(Long ingredientId);

    @EntityGraph(attributePaths = "ingredient")
    List<RecipeDetail> findByProductVariantIdOrderByIdAsc(Long productVariantId);

    boolean existsByProductVariantIdAndIngredientId(Long productVariantId, Long ingredientId);
}
