package com.bluecake.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "cart_items", uniqueConstraints =
    @UniqueConstraint(name = "uk_cart_items_1", columnNames = {"cart_id", "product_variant_id"}))
public class CartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_cart_items_cart_id"))
    private Cart cart;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_variant_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_cart_items_product_variant_id"))
    private ProductVariant productVariant;

    @Column(nullable = false)
    private Integer quantity;

    public Long getId() {
        return id;
    }

    public Cart getCart() {
        return cart;
    }

    void setCart(Cart cart) {
        this.cart = cart;
    }

    public ProductVariant getProductVariant() {
        return productVariant;
    }

    public void setProductVariant(ProductVariant productVariant) {
        this.productVariant = productVariant;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
