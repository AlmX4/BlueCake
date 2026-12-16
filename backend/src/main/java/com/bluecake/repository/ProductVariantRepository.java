package com.bluecake.repository;

import com.bluecake.entity.ProductVariant;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    @EntityGraph(attributePaths = {"product", "recipeDetails.ingredient"})
    List<ProductVariant> findAllByProductIdOrderByIdAsc(Long productId);

    @EntityGraph(attributePaths = {"product", "recipeDetails.ingredient"})
    List<ProductVariant> findAllByProductIdAndActiveTrueOrderByIdAsc(Long productId);

    @EntityGraph(attributePaths = {"product", "recipeDetails.ingredient"})
    List<ProductVariant> findAllByProductIdInAndActiveTrue(Collection<Long> productIds);

    @Override
    @EntityGraph(attributePaths = {"product", "recipeDetails.ingredient"})
    Optional<ProductVariant> findById(Long id);

    @EntityGraph(attributePaths = {"product"})
    List<ProductVariant> findAllByOrderByIdAsc();

    @Modifying(clearAutomatically = true)
    @Query("""
            update ProductVariant v
            set v.size = :size, v.flavor = :flavor, v.price = :price
            where v.id = :id
            """)
    void updateDetails(@Param("id") Long id, @Param("size") String size,
                       @Param("flavor") String flavor, @Param("price") BigDecimal price);

    @Modifying(clearAutomatically = true)
    @Query("update ProductVariant v set v.active = :active where v.id = :id")
    void updateActiveStatus(@Param("id") Long id, @Param("active") Boolean active);

    @Modifying
    @Query("""
            update ProductVariant v
            set v.finishedStock = v.finishedStock + :delta
            where v.id = :id and v.finishedStock between :minimum and :maximum
            """)
    int adjustFinishedStock(@Param("id") Long id, @Param("delta") int delta,
                            @Param("minimum") int minimum, @Param("maximum") int maximum);
}
