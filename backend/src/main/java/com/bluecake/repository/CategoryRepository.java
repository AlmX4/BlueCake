package com.bluecake.repository;

import com.bluecake.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    @Modifying
    @Query("delete from Category category where category.id = :id")
    int deleteCategory(@Param("id") Long id);
}
