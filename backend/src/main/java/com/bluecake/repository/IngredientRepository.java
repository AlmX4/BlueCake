package com.bluecake.repository;

import com.bluecake.entity.Ingredient;
import com.bluecake.enums.UnitOfMeasure;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * JPA repository for {@link Ingredient} persistence, targeted updates, locking, and uniqueness checks.
 */
public interface IngredientRepository extends JpaRepository<Ingredient, Long> {

    List<Ingredient> findAllByOrderByNameAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Ingredient i WHERE i.id = :id")
    Optional<Ingredient> findByIdForUpdate(@Param("id") Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Ingredient i SET i.name = :name WHERE i.id = :id")
    int updateName(@Param("id") Long id, @Param("name") String name);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Ingredient i
            SET i.name = :name, i.unitOfMeasure = :unitOfMeasure
            WHERE i.id = :id
              AND NOT EXISTS (SELECT 1 FROM RecipeDetail r WHERE r.ingredient.id = :id)
              AND NOT EXISTS (SELECT 1 FROM IngredientMovement m WHERE m.ingredient.id = :id)
            """)
    int updateDetailsIfNoHistory(
            @Param("id") Long id,
            @Param("name") String name,
            @Param("unitOfMeasure") UnitOfMeasure unitOfMeasure);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Ingredient i SET i.active = :active WHERE i.id = :id")
    int updateActiveStatus(@Param("id") Long id, @Param("active") Boolean active);
}
