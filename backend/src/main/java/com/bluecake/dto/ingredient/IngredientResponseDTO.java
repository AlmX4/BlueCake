package com.bluecake.dto.ingredient;

import com.bluecake.enums.UnitOfMeasure;

/**
 * Response payload representing an ingredient and its current read-only stock.
 */
public class IngredientResponseDTO {

    private Long id;
    private String name;
    private UnitOfMeasure unitOfMeasure;
    private Double stock;
    private Boolean active;

    public IngredientResponseDTO() {
    }

    public IngredientResponseDTO(Long id, String name, UnitOfMeasure unitOfMeasure, Double stock, Boolean active) {
        this.id = id;
        this.name = name;
        this.unitOfMeasure = unitOfMeasure;
        this.stock = stock;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public UnitOfMeasure getUnitOfMeasure() {
        return unitOfMeasure;
    }

    public void setUnitOfMeasure(UnitOfMeasure unitOfMeasure) {
        this.unitOfMeasure = unitOfMeasure;
    }

    public Double getStock() {
        return stock;
    }

    public void setStock(Double stock) {
        this.stock = stock;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
