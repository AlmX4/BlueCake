package com.bluecake.repository;

import com.bluecake.entity.Order;
import com.bluecake.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findFirstByUserIdAndStatusOrderByIdAsc(Long userId, OrderStatus status);
}
