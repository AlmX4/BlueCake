package com.bluecake.repository;

import com.bluecake.entity.ProductMovement;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductMovementRepository extends JpaRepository<ProductMovement, Long> {

    List<ProductMovement> findAllByOrderItemOrderId(Long orderId);

    @EntityGraph(attributePaths = {"orderItem", "orderItem.order", "orderItem.productVariant"})
    List<ProductMovement> findAllByOrderByCreatedAtDescIdDesc();
}
