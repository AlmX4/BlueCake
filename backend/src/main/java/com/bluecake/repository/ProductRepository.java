package com.bluecake.repository;

import com.bluecake.entity.Category;
import com.bluecake.entity.Product;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @EntityGraph(attributePaths = "category")
    List<Product> findAllByOrderByNameAscIdAsc();

    @Modifying(clearAutomatically = true)
    @Query("""
            update Product p
               set p.category = :category, p.name = :name, p.description = :description, p.imageUrl = :imageUrl
             where p.id = :id
            """)
    void updateDetails(@Param("id") Long id, @Param("category") Category category, @Param("name") String name,
                       @Param("description") String description, @Param("imageUrl") String imageUrl);

    @Modifying(clearAutomatically = true)
    @Query("update Product p set p.active = :active where p.id = :id")
    void updateActiveStatus(@Param("id") Long id, @Param("active") Boolean active);
}
