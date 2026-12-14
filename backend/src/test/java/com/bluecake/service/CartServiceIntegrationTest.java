package com.bluecake.service;

import com.bluecake.dto.cart.AddCartItemRequestDTO;
import com.bluecake.dto.cart.CartResponseDTO;
import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.entity.Cart;
import com.bluecake.entity.Category;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.Order;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.Role;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.ConflictException;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartServiceIntegrationTest {

    @Autowired private CartService cartService;
    @Autowired private RecipeService recipeService;
    @Autowired private UserRepository userRepository;
    @Autowired private CartRepository cartRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository productVariantRepository;
    @Autowired private IngredientRepository ingredientRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> cartIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> variantIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> ingredientIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (Long cartId : cartIds) {
            jdbcTemplate.update("DELETE FROM cart_items WHERE cart_id = ?", cartId);
            jdbcTemplate.update("DELETE FROM carts WHERE id = ?", cartId);
        }
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
        }
        for (Long variantId : variantIds) {
            jdbcTemplate.update("DELETE FROM recipe_details WHERE product_variant_id = ?", variantId);
            jdbcTemplate.update("DELETE FROM product_variants WHERE id = ?", variantId);
        }
        for (Long productId : productIds) {
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        for (Long categoryId : categoryIds) {
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
        }
        for (Long ingredientId : ingredientIds) {
            jdbcTemplate.update("DELETE FROM ingredients WHERE id = ?", ingredientId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        orderIds.clear();
        cartIds.clear();
        userIds.clear();
        variantIds.clear();
        productIds.clear();
        categoryIds.clear();
        ingredientIds.clear();
    }

    @Test
    void shouldPersistNewItemAndAccumulateQuantityForSameVariantWithoutDeductingStock() {
        User client = createClientWithCart();
        authenticate(client);

        Product product = createProduct();
        ProductVariant variant = createVariant(product, "Mediana", "Chocolate", new BigDecimal("55000.00"));
        Ingredient flour = createIngredient(UnitOfMeasure.GRAM, 500.0);
        recipeService.addIngredient(variant.getId(), new RecipeDetailRequestDTO(flour.getId(), 100.0));

        CartResponseDTO first = cartService.addItem(new AddCartItemRequestDTO(variant.getId(), 2));
        assertEquals(1, first.items().size());
        assertEquals(2, first.items().get(0).quantity());
        assertEquals(new BigDecimal("110000.00"), first.subtotal());
        assertFalse(first.locked());
        assertNull(first.pendingOrderId());
        assertTrue(first.available());

        CartResponseDTO second = cartService.addItem(new AddCartItemRequestDTO(variant.getId(), 3));
        assertEquals(1, second.items().size());
        assertEquals(first.items().get(0).id(), second.items().get(0).id());
        assertEquals(5, second.items().get(0).quantity());
        assertEquals(new BigDecimal("275000.00"), second.items().get(0).subtotal());
        assertEquals(new BigDecimal("275000.00"), second.subtotal());

        Integer itemRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE cart_id = ?", Integer.class, first.id());
        Integer persistedQty = jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE cart_id = ? AND product_variant_id = ?",
                Integer.class, first.id(), variant.getId());
        assertEquals(1, itemRows);
        assertEquals(5, persistedQty);
        assertEquals(500.0, stockOf(flour.getId()));
    }

    @Test
    void shouldAccumulateSharedIngredientAcrossTwoVariantsAndRejectExcessWith409() {
        User client = createClientWithCart();
        authenticate(client);

        Product product = createProduct();
        ProductVariant firstVariant = createVariant(product, "Mediana", "Chocolate", new BigDecimal("40000.00"));
        ProductVariant secondVariant = createVariant(product, "Grande", "Vainilla", new BigDecimal("60000.00"));
        Ingredient shared = createIngredient(UnitOfMeasure.GRAM, 10.0);

        recipeService.addIngredient(firstVariant.getId(), new RecipeDetailRequestDTO(shared.getId(), 3.0));
        recipeService.addIngredient(secondVariant.getId(), new RecipeDetailRequestDTO(shared.getId(), 4.0));

        // 2 x 3.0 = 6.0 <= 10.0
        CartResponseDTO afterFirst = cartService.addItem(new AddCartItemRequestDTO(firstVariant.getId(), 2));
        assertEquals(1, afterFirst.items().size());

        // 6.0 + 1 x 4.0 = 10.0 <= 10.0
        CartResponseDTO afterSecond = cartService.addItem(new AddCartItemRequestDTO(secondVariant.getId(), 1));
        assertEquals(2, afterSecond.items().size());
        assertEquals(firstVariant.getId(), afterSecond.items().get(0).variantId());
        assertEquals(secondVariant.getId(), afterSecond.items().get(1).variantId());
        assertEquals(new BigDecimal("140000.00"), afterSecond.subtotal());

        // Adding 1 more of firstVariant would require 3 x 3.0 + 1 x 4.0 = 13.0 > 10.0
        assertThrows(ConflictException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(firstVariant.getId(), 1)));

        Integer persistedFirstQty = jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE cart_id = ? AND product_variant_id = ?",
                Integer.class, afterSecond.id(), firstVariant.getId());
        Integer persistedSecondQty = jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE cart_id = ? AND product_variant_id = ?",
                Integer.class, afterSecond.id(), secondVariant.getId());
        assertEquals(2, persistedFirstQty);
        assertEquals(1, persistedSecondQty);
        assertEquals(10.0, stockOf(shared.getId()));
    }

    @Test
    void shouldRejectAddingItemWhenClientHasPendingOrder() {
        User client = createClientWithCart();
        authenticate(client);

        Product product = createProduct();
        ProductVariant variant = createVariant(product, "Mediana", "Fresa", new BigDecimal("45000.00"));
        Ingredient ingredient = createIngredient(UnitOfMeasure.GRAM, 100.0);
        recipeService.addIngredient(variant.getId(), new RecipeDetailRequestDTO(ingredient.getId(), 10.0));

        createPendingOrder(client);

        assertThrows(ConflictException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(variant.getId(), 1)));

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE cart_id = ?", Integer.class, cartIds.get(0));
        assertEquals(0, count);
    }

    private void authenticate(User user) {
        AuthenticatedUser principal = AuthenticatedUser.from(user);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private User createClientWithCart() {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setFirstName("Laura");
        user.setLastName("CartTest");
        user.setEmail("cart-" + suffix + "@example.com");
        user.setPassword("$2a$10$dummyEncodedPasswordHashForTest012345678901234567890");
        user.setPhone("3001234567");
        user.setRole(Role.CLIENT);
        userRepository.saveAndFlush(user);
        userIds.add(user.getId());

        Cart cart = new Cart();
        cart.setUser(user);
        cartRepository.saveAndFlush(cart);
        cartIds.add(cart.getId());
        return user;
    }

    private Order createPendingOrder(User user) {
        Order order = new Order();
        order.setUser(user);
        order.setStatus(OrderStatus.PENDING);
        order.setSubtotal(new BigDecimal("45000.00"));
        order.setDeliveryFee(new BigDecimal("5000.00"));
        order.setTotal(new BigDecimal("50000.00"));
        order.setCreatedAt(LocalDateTime.now());
        order.setDeliveryDate(LocalDateTime.now().plusDays(3));
        order.setRecipientName("Laura CartTest");
        order.setRecipientPhone("3001234567");
        order.setDeliveryAddress("Calle 10 # 3-25");
        order.setDeliveryNeighborhood("Centro");
        order.setDeliveryCity("Cúcuta");
        orderRepository.saveAndFlush(order);
        orderIds.add(order.getId());
        return order;
    }

    private Product createProduct() {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setName("Cart Category " + suffix);
        category.setDescription("Cart integration test category");
        categoryRepository.saveAndFlush(category);
        categoryIds.add(category.getId());

        Product product = new Product();
        product.setCategory(category);
        product.setName("Cart Product " + suffix);
        product.setDescription("Cart integration test product");
        product.setImageUrl("https://example.com/cart-cake.png");
        product.setActive(true);
        productRepository.saveAndFlush(product);
        productIds.add(product.getId());
        return product;
    }

    private ProductVariant createVariant(Product product, String size, String flavor, BigDecimal price) {
        ProductVariant variant = new ProductVariant();
        variant.setSize(size + " " + UUID.randomUUID());
        variant.setFlavor(flavor);
        variant.setPrice(price);
        variant.setFinishedStock(0);
        variant.setActive(true);
        product.addVariant(variant);
        productVariantRepository.saveAndFlush(variant);
        variantIds.add(variant.getId());
        return variant;
    }

    private Ingredient createIngredient(UnitOfMeasure unitOfMeasure, double stock) {
        Ingredient ingredient = new Ingredient();
        ingredient.setName("Cart Ingredient " + UUID.randomUUID());
        ingredient.setUnitOfMeasure(unitOfMeasure);
        ingredient.setStock(stock);
        ingredient.setActive(true);
        ingredientRepository.saveAndFlush(ingredient);
        ingredientIds.add(ingredient.getId());
        return ingredient;
    }

    private Double stockOf(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, ingredientId);
    }
}
