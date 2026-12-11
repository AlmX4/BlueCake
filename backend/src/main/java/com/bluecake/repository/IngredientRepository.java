package com.bluecake.repository;

import com.bluecake.entity.Ingredient;
import com.bluecake.enums.UnitOfMeasure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * JPA repository for {@link Ingredient} persistence, targeted updates, and uniqueness checks.
 */
public interface IngredientRepository extends JpaRepository<Ingredient, Long> {

    List<Ingredient> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Ingredient i SET i.name = :name, i.unitOfMeasure = :unitOfMeasure WHERE i.id = :id")
    int updateDetails(
            @Param("id") Long id,
            @Param("name") String name,
            @Param("unitOfMeasure") UnitOfMeasure unitOfMeasure);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Ingredient i SET i.active = :active WHERE i.id = :id")
    int updateActiveStatus(@Param("id") Long id, @Param("active") Boolean active);
}
