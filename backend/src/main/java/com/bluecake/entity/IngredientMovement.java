package com.bluecake.entity;

import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "ingredient_movements")
public class IngredientMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_ingredient_movements_ingredient_id"))
    private Ingredient ingredient;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "order_id", nullable = true,
            foreignKey = @ForeignKey(name = "fk_ingredient_movements_order_id"))
    private Order order;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private MovementType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private IngredientMovementReason reason;

    @Column(nullable = false)
    private Double quantity;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected IngredientMovement() {
    }

    public IngredientMovement(Ingredient ingredient, Order order, MovementType type,
                              IngredientMovementReason reason, Double quantity,
                              String description, LocalDateTime createdAt) {
        this.ingredient = ingredient;
        this.order = order;
        this.type = type;
        this.reason = reason;
        this.quantity = quantity;
        this.description = description;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public Order getOrder() {
        return order;
    }

    public MovementType getType() {
        return type;
    }

    public IngredientMovementReason getReason() {
        return reason;
    }

    public Double getQuantity() {
        return quantity;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
