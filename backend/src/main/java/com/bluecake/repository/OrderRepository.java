package com.bluecake.repository;

import com.bluecake.entity.Order;
import com.bluecake.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findFirstByUserIdAndStatusOrderByIdAsc(Long userId, OrderStatus status);

    List<Order> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT o FROM Order o
            WHERE (:status IS NULL OR o.status = :status)
              AND (:fromDate IS NULL OR o.createdAt >= :fromDate)
              AND (:throughDate IS NULL OR o.createdAt <= :throughDate)
            ORDER BY o.createdAt DESC, o.id DESC
            """)
    List<Order> findForAdministration(@Param("status") OrderStatus status,
                                      @Param("fromDate") LocalDateTime fromDate,
                                      @Param("throughDate") LocalDateTime throughDate);
}
