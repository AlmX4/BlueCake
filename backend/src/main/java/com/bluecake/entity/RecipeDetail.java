package com.bluecake.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "recipe_details", uniqueConstraints =
    @UniqueConstraint(name = "uk_recipe_details_1", columnNames = {"product_variant_id", "ingredient_id"}))
public class RecipeDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_variant_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_recipe_details_product_variant_id"))
    private ProductVariant productVariant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_recipe_details_ingredient_id"))
    private Ingredient ingredient;

    @Column(nullable = false)
    private Double quantity;

    public Long getId() {
        return id;
    }

    public ProductVariant getProductVariant() {
        return productVariant;
    }

    void setProductVariant(ProductVariant productVariant) {
        this.productVariant = productVariant;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public void setIngredient(Ingredient ingredient) {
        this.ingredient = ingredient;
    }

    public Double getQuantity() {
        return quantity;
    }

    public void setQuantity(Double quantity) {
        this.quantity = quantity;
    }
}
