package com.bluecake.service;

import com.bluecake.dto.inventory.FinishedStockResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.dto.inventory.ProductMovementResponseDTO;
import com.bluecake.entity.Category;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.Order;
import com.bluecake.entity.OrderItem;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.ProductMovementReason;
import com.bluecake.enums.Role;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class InventoryQueryIntegrationTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository productVariantRepository;

    @Autowired
    private IngredientRepository ingredientRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();
    private final List<Long> variantIds = new ArrayList<>();
    private final List<Long> ingredientIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM product_movements WHERE order_item_id IN "
                    + "(SELECT id FROM order_items WHERE order_id = ?)", orderId);
            jdbcTemplate.update("DELETE FROM ingredient_movements WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM order_items WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
        }
        for (Long ingredientId : ingredientIds) {
            jdbcTemplate.update("DELETE FROM ingredient_movements WHERE ingredient_id = ?", ingredientId);
            jdbcTemplate.update("DELETE FROM ingredients WHERE id = ?", ingredientId);
        }
        for (Long variantId : variantIds) {
            jdbcTemplate.update("DELETE FROM product_variants WHERE id = ?", variantId);
        }
        for (Long productId : productIds) {
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        for (Long categoryId : categoryIds) {
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        orderIds.clear();
        userIds.clear();
        categoryIds.clear();
        productIds.clear();
        variantIds.clear();
        ingredientIds.clear();
    }

    @Test
    void finishedAndIngredientQueriesShouldReflectPersistedStockAndMovements() {
        ProductVariant variant = createProductVariant();
        User client = createUser();
        Order order = createReadyOrder(client, variant, 2);
        LocalDateTime now = LocalDateTime.now().withNano(0);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.executeWithoutResult(status ->
                inventoryService.recordFinishedProducts(order, ProductMovementReason.PRODUCTION_COMPLETED, now));

        FinishedStockResponseDTO finishedReady = inventoryService.listFinishedStock().stream()
                .filter(item -> variant.getId().equals(item.variantId()))
                .findFirst()
                .orElseThrow();
        assertEquals(2, finishedReady.finishedStock());
        assertTrue(finishedReady.orders().stream()
                .anyMatch(item -> order.getId().equals(item.orderId()) && item.quantity() == 2));
        List<ProductMovementResponseDTO> productionMovements = inventoryService.listProductMovements().stream()
                .filter(item -> order.getId().equals(item.orderId()))
                .toList();
        assertEquals(1, productionMovements.size());
        assertEquals(ProductMovementReason.PRODUCTION_COMPLETED, productionMovements.get(0).reason());
        assertEquals(MovementType.IN, productionMovements.get(0).type());
        assertEquals("Torta de prueba", productionMovements.get(0).productName());
        assertEquals(2, productionMovements.get(0).quantity());

        jdbcTemplate.update("UPDATE orders SET status = 'SHIPPED' WHERE id = ?", order.getId());
        transactionTemplate.executeWithoutResult(status ->
                inventoryService.recordFinishedProducts(order, ProductMovementReason.ORDER_SHIPMENT, now));

        FinishedStockResponseDTO finishedShipped = inventoryService.listFinishedStock().stream()
                .filter(item -> variant.getId().equals(item.variantId()))
                .findFirst()
                .orElseThrow();
        assertEquals(0, finishedShipped.finishedStock());
        assertTrue(finishedShipped.orders().isEmpty());
        List<ProductMovementResponseDTO> orderMovements = inventoryService.listProductMovements().stream()
                .filter(item -> order.getId().equals(item.orderId()))
                .toList();
        assertEquals(2, orderMovements.size());
        assertTrue(orderMovements.stream().anyMatch(item ->
                item.reason() == ProductMovementReason.ORDER_SHIPMENT && item.type() == MovementType.OUT));

        Ingredient ingredient = createIngredient();
        inventoryService.registerManualMovement(new IngredientMovementRequestDTO(
                ingredient.getId(), MovementType.IN, IngredientMovementReason.RESTOCK, 25.5,
                "Compra de prueba"));

        List<IngredientMovementResponseDTO> ingredientMovements = inventoryService.listIngredientMovements().stream()
                .filter(item -> ingredient.getId().equals(item.getIngredientId()))
                .toList();
        assertEquals(1, ingredientMovements.size());
        assertEquals(25.5, ingredientMovements.get(0).getQuantity());
        assertEquals(MovementType.IN, ingredientMovements.get(0).getType());
        assertEquals(IngredientMovementReason.RESTOCK, ingredientMovements.get(0).getReason());
        assertEquals(null, ingredientMovements.get(0).getOrderId());

        Integer stockBeforeQueries = jdbcTemplate.queryForObject(
                "SELECT finished_stock FROM product_variants WHERE id = ?", Integer.class, variant.getId());
        Integer movementCountBeforeQueries = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_movements WHERE order_item_id IN "
                        + "(SELECT id FROM order_items WHERE order_id = ?)", Integer.class, order.getId());
        inventoryService.listFinishedStock();
        inventoryService.listProductMovements();
        inventoryService.listIngredientMovements();
        assertEquals(stockBeforeQueries, jdbcTemplate.queryForObject(
                "SELECT finished_stock FROM product_variants WHERE id = ?", Integer.class, variant.getId()));
        assertEquals(movementCountBeforeQueries, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_movements WHERE order_item_id IN "
                        + "(SELECT id FROM order_items WHERE order_id = ?)", Integer.class, order.getId()));
    }

    private User createUser() {
        User user = new User();
        user.setFirstName("Inventario");
        user.setLastName("Prueba");
        user.setEmail("inventory-query-" + UUID.randomUUID() + "@example.com");
        user.setPassword("encoded-password");
        user.setPhone("3001234567");
        user.setRole(Role.CLIENT);
        userRepository.saveAndFlush(user);
        userIds.add(user.getId());
        return user;
    }

    private ProductVariant createProductVariant() {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setName("Inventory Query Category " + suffix);
        category.setDescription("Inventory query integration test category");
        categoryRepository.saveAndFlush(category);
        categoryIds.add(category.getId());

        Product product = new Product();
        product.setCategory(category);
        product.setName("Inventory Query Product " + suffix);
        product.setDescription("Inventory query integration test product");
        product.setImageUrl("https://example.com/cake.png");
        product.setActive(true);
        productRepository.saveAndFlush(product);
        productIds.add(product.getId());

        ProductVariant variant = new ProductVariant();
        variant.setSize("Mediana");
        variant.setFlavor("Chocolate");
        variant.setPrice(BigDecimal.valueOf(50_000));
        variant.setFinishedStock(0);
        variant.setActive(true);
        product.addVariant(variant);
        productVariantRepository.saveAndFlush(variant);
        variantIds.add(variant.getId());
        return variant;
    }

    private Order createReadyOrder(User client, ProductVariant variant, int quantity) {
        Order order = new Order();
        order.setUser(client);
        order.setStatus(OrderStatus.READY);
        order.setSubtotal(BigDecimal.valueOf(100_000));
        order.setDeliveryFee(BigDecimal.valueOf(5_000));
        order.setTotal(BigDecimal.valueOf(105_000));
        order.setCreatedAt(LocalDateTime.now().minusDays(1).withNano(0));
        order.setDeliveryDate(LocalDateTime.now().plusDays(2).withNano(0));
        order.setRecipientName("Inventario Prueba");
        order.setRecipientPhone("3001234567");
        order.setDeliveryAddress("Calle 1 # 2-3");
        order.setDeliveryNeighborhood("Centro");
        order.setDeliveryCity("Cúcuta");

        OrderItem item = new OrderItem();
        item.setProductVariant(variant);
        item.setProductName("Torta de prueba");
        item.setSize("Mediana");
        item.setFlavor("Chocolate");
        item.setQuantity(quantity);
        item.setUnitPrice(BigDecimal.valueOf(50_000));
        order.addItem(item);
        orderRepository.saveAndFlush(order);
        orderIds.add(order.getId());
        return order;
    }

    private Ingredient createIngredient() {
        Ingredient ingredient = new Ingredient();
        ingredient.setName("Inventory Query Ingredient " + UUID.randomUUID());
        ingredient.setUnitOfMeasure(UnitOfMeasure.GRAM);
        ingredient.setStock(0.0);
        ingredient.setActive(true);
        ingredientRepository.saveAndFlush(ingredient);
        ingredientIds.add(ingredient.getId());
        return ingredient;
    }
}
