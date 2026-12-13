package com.bluecake.dto.inventory;

import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.UnitOfMeasure;

import java.time.LocalDateTime;

/**
 * Response payload describing a persisted ingredient movement.
 */
public class IngredientMovementResponseDTO {

    private Long id;
    private Long ingredientId;
    private String ingredientName;
    private UnitOfMeasure unitOfMeasure;
    private Long orderId;
    private MovementType type;
    private IngredientMovementReason reason;
    private Double quantity;
    private String description;
    private LocalDateTime createdAt;

    public IngredientMovementResponseDTO() {
    }

    public IngredientMovementResponseDTO(Long id, Long ingredientId, String ingredientName,
                                         UnitOfMeasure unitOfMeasure, Long orderId, MovementType type,
                                         IngredientMovementReason reason, Double quantity,
                                         String description, LocalDateTime createdAt) {
        this.id = id;
        this.ingredientId = ingredientId;
        this.ingredientName = ingredientName;
        this.unitOfMeasure = unitOfMeasure;
        this.orderId = orderId;
        this.type = type;
        this.reason = reason;
        this.quantity = quantity;
        this.description = description;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getIngredientId() {
        return ingredientId;
    }

    public void setIngredientId(Long ingredientId) {
        this.ingredientId = ingredientId;
    }

    public String getIngredientName() {
        return ingredientName;
    }

    public void setIngredientName(String ingredientName) {
        this.ingredientName = ingredientName;
    }

    public UnitOfMeasure getUnitOfMeasure() {
        return unitOfMeasure;
    }

    public void setUnitOfMeasure(UnitOfMeasure unitOfMeasure) {
        this.unitOfMeasure = unitOfMeasure;
    }

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }

    public MovementType getType() {
        return type;
    }

    public void setType(MovementType type) {
        this.type = type;
    }

    public IngredientMovementReason getReason() {
        return reason;
    }

    public void setReason(IngredientMovementReason reason) {
        this.reason = reason;
    }

    public Double getQuantity() {
        return quantity;
    }

    public void setQuantity(Double quantity) {
        this.quantity = quantity;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
