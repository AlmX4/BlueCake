package com.bluecake.entity;

import com.bluecake.enums.MovementType;
import com.bluecake.enums.ProductMovementReason;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "product_movements")
public class ProductMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_product_movements_order_item_id"))
    private OrderItem orderItem;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private MovementType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private ProductMovementReason reason;

    @Column(nullable = false)
    private Integer quantity;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ProductMovement() {
    }

    public ProductMovement(OrderItem orderItem, MovementType type, ProductMovementReason reason,
                           Integer quantity, String description, LocalDateTime createdAt) {
        this.orderItem = orderItem;
        this.type = type;
        this.reason = reason;
        this.quantity = quantity;
        this.description = description;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public OrderItem getOrderItem() {
        return orderItem;
    }

    public MovementType getType() {
        return type;
    }

    public ProductMovementReason getReason() {
        return reason;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
