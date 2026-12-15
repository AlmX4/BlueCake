package com.bluecake.repository;

import com.bluecake.entity.Order;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Read-only Spring Data JPA repository for administrative sales reports (MOD-09).
 */
public interface ReportRepository extends Repository<Order, Long> {

    @Query("""
            SELECT COALESCE(SUM(o.total), 0)
            FROM Order o
            WHERE o.status = :deliveredStatus
              AND o.deliveredAt IS NOT NULL
              AND (:startInclusive IS NULL OR o.deliveredAt >= :startInclusive)
              AND (:endExclusive IS NULL OR o.deliveredAt < :endExclusive)
              AND EXISTS (
                  SELECT 1
                  FROM Payment p
                  WHERE p.order = o
                    AND p.status = :approvedStatus
                    AND p.refundedAt IS NULL
              )
              AND NOT EXISTS (
                  SELECT 1
                  FROM Payment pr
                  WHERE pr.order = o
                    AND (pr.status = :refundedStatus OR pr.refundedAt IS NOT NULL)
              )
            """)
    BigDecimal sumEffectiveSales(
            @Param("deliveredStatus") OrderStatus deliveredStatus,
            @Param("approvedStatus") PaymentStatus approvedStatus,
            @Param("refundedStatus") PaymentStatus refundedStatus,
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive);

    @Query("""
            SELECT COUNT(o)
            FROM Order o
            WHERE (:startInclusive IS NULL OR o.createdAt >= :startInclusive)
              AND (:endExclusive IS NULL OR o.createdAt < :endExclusive)
            """)
    long countOrders(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive);
}
