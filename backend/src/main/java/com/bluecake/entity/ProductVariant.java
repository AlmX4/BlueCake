package com.bluecake.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "product_variants", uniqueConstraints =
    @UniqueConstraint(name = "uk_product_variants_1", columnNames = {"product_id", "size", "flavor"}))
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_product_variants_product_id"))
    private Product product;

    @Column(nullable = false, length = 60)
    private String size;

    @Column(nullable = false, length = 80)
    private String flavor;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "finished_stock", nullable = false)
    private Integer finishedStock = 0;

    @Column(nullable = false)
    private Boolean active = true;

    @OneToMany(mappedBy = "productVariant")
    private List<RecipeDetail> recipeDetails = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    void setProduct(Product product) {
        this.product = product;
    }

    public String getSize() {
        return size;
    }

    public void setSize(String size) {
        this.size = size;
    }

    public String getFlavor() {
        return flavor;
    }

    public void setFlavor(String flavor) {
        this.flavor = flavor;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Integer getFinishedStock() {
        return finishedStock;
    }

    public void setFinishedStock(Integer finishedStock) {
        this.finishedStock = finishedStock;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public List<RecipeDetail> getRecipeDetails() {
        return List.copyOf(recipeDetails);
    }

    public void addRecipeDetail(RecipeDetail detail) {
        if (detail.getProductVariant() != null) {
            throw new IllegalArgumentException("RecipeDetail already has a productVariant");
        }
        detail.setProductVariant(this);
        recipeDetails.add(detail);
    }
}
