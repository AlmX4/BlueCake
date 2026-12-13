package com.bluecake.dto.inventory;

import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request payload for registering a manual ingredient movement.
 *
 * <p>The movement type and reason must be validated together by the service because only
 * the manual combinations are accepted.</p>
 */
public class IngredientMovementRequestDTO {

    @NotNull(message = "Ingredient id is required")
    @Positive(message = "Ingredient id must be positive")
    private Long ingredientId;

    @NotNull(message = "Movement type is required")
    private MovementType type;

    @NotNull(message = "Movement reason is required")
    private IngredientMovementReason reason;

    @NotNull(message = "Quantity is required")
    private Double quantity;

    @NotBlank(message = "Description is required")
    @Size(max = 255, message = "Description must not exceed 255 characters")
    private String description;

    public IngredientMovementRequestDTO() {
    }

    public IngredientMovementRequestDTO(Long ingredientId, MovementType type,
                                        IngredientMovementReason reason, Double quantity,
                                        String description) {
        this.ingredientId = ingredientId;
        this.type = type;
        this.reason = reason;
        this.quantity = quantity;
        this.description = description;
    }

    public Long getIngredientId() {
        return ingredientId;
    }

    public void setIngredientId(Long ingredientId) {
        this.ingredientId = ingredientId;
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
}
