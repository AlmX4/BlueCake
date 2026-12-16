package com.bluecake.service;

import com.bluecake.dto.order.CreateOrderRequestDTO;
import com.bluecake.dto.order.OrderResponseDTO;
import com.bluecake.dto.payment.PaymentRequestDTO;
import com.bluecake.dto.payment.PaymentResponseDTO;
import com.bluecake.dto.payment.PaymentResultResponseDTO;
import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.Cart;
import com.bluecake.entity.CartItem;
import com.bluecake.entity.Category;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.enums.Role;
import com.bluecake.exception.ConflictException;
import com.bluecake.repository.AddressRepository;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class PaymentIntegrationTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private RecipeService recipeService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository productVariantRepository;

    @Autowired
    private IngredientRepository ingredientRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> cartIds = new ArrayList<>();
    private final List<Long> addressIds = new ArrayList<>();
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();
    private final List<Long> variantIds = new ArrayList<>();
    private final List<Long> ingredientIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM payments WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM ingredient_movements WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM order_items WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
        }
        for (Long cartId : cartIds) {
            jdbcTemplate.update("DELETE FROM cart_items WHERE cart_id = ?", cartId);
            jdbcTemplate.update("DELETE FROM carts WHERE id = ?", cartId);
        }
        for (Long addressId : addressIds) {
            jdbcTemplate.update("DELETE FROM addresses WHERE id = ?", addressId);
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
        userIds.clear();
        cartIds.clear();
        addressIds.clear();
        categoryIds.clear();
        productIds.clear();
        variantIds.clear();
        ingredientIds.clear();
    }

    @Test
    void rejectedPaymentShouldKeepPendingAndAllowRetry() {
        Catalog catalog = createCatalog(10.0, 2.0);
        ClientFixture client = createClient(catalog.variant(), 3);
        authenticate(client.user());

        PaymentResultResponseDTO rejected = paymentService.simulatePayment(
                client.orderId(), new PaymentRequestDTO(false));

        assertEquals("REJECTED", rejected.payment().status().name());
        assertEquals(OrderStatus.PENDING, rejected.orderStatus());
        assertEquals(10.0, stockOf(catalog.ingredient().getId()));
        assertEquals(1, cartItemCount(client.cart().getId()));
        assertEquals(1, paymentCount(client.orderId()));
        assertEquals(0, movementCount(client.orderId()));

        PaymentResultResponseDTO approved = paymentService.simulatePayment(
                client.orderId(), new PaymentRequestDTO(true));

        assertEquals("APPROVED", approved.payment().status().name());
        assertEquals(OrderStatus.CONFIRMED, approved.orderStatus());
        assertEquals(4.0, stockOf(catalog.ingredient().getId()));
        assertEquals(0, cartItemCount(client.cart().getId()));
        assertEquals(2, paymentCount(client.orderId()));
        assertEquals(1, movementCount(client.orderId()));
        assertEquals("CONFIRMED", orderStatus(client.orderId()));
        assertEquals(1, approvedPaymentCount(client.orderId()));
    }

    @Test
    void approvalShouldRollbackWhenStockIsInsufficient() {
        Catalog catalog = createCatalog(10.0, 2.0);
        ClientFixture client = createClient(catalog.variant(), 2);
        jdbcTemplate.update("UPDATE ingredients SET stock = 0 WHERE id = ?", catalog.ingredient().getId());
        authenticate(client.user());

        assertThrows(ConflictException.class, () -> paymentService.simulatePayment(
                client.orderId(), new PaymentRequestDTO(true)));

        assertEquals("PENDING", orderStatus(client.orderId()));
        assertEquals(0, paymentCount(client.orderId()));
        assertEquals(0.0, stockOf(catalog.ingredient().getId()));
        assertEquals(1, cartItemCount(client.cart().getId()));
        assertEquals(0, movementCount(client.orderId()));
    }

    @Test
    void concurrentApprovalsForSameOrderShouldConfirmOnlyOnce() throws Exception {
        Catalog catalog = createCatalog(10.0, 2.0);
        ClientFixture client = createClient(catalog.variant(), 3);
        SecurityContextHolder.clearContext();

        List<String> results = runConcurrently(
                () -> attemptApproval(client.user(), client.orderId()),
                () -> attemptApproval(client.user(), client.orderId()));

        assertEquals(1, results.stream().filter("CONFIRMED"::equals).count());
        assertEquals(1, results.stream().filter("CONFLICT"::equals).count());
        assertEquals(OrderStatus.CONFIRMED, OrderStatus.valueOf(orderStatus(client.orderId())));
        assertEquals(4.0, stockOf(catalog.ingredient().getId()));
        assertEquals(1, approvedPaymentCount(client.orderId()));
        assertEquals(1, movementCount(client.orderId()));
        assertEquals(0, cartItemCount(client.cart().getId()));
    }

    @Test
    void concurrentOrdersShouldNotOversellSharedIngredient() throws Exception {
        Catalog catalog = createCatalog(1.0, 1.0);
        ClientFixture first = createClient(catalog.variant(), 1);
        ClientFixture second = createClient(catalog.variant(), 1);
        SecurityContextHolder.clearContext();

        List<String> results = runConcurrently(
                () -> attemptApproval(first.user(), first.orderId()),
                () -> attemptApproval(second.user(), second.orderId()));

        assertEquals(1, results.stream().filter("CONFIRMED"::equals).count());
        assertEquals(1, results.stream().filter("CONFLICT"::equals).count());
        assertEquals(0.0, stockOf(catalog.ingredient().getId()));
        assertEquals(1, approvedPaymentCount(first.orderId())
                + approvedPaymentCount(second.orderId()));
        assertEquals(1, movementCount(first.orderId()) + movementCount(second.orderId()));

        int confirmedOrders = ("CONFIRMED".equals(orderStatus(first.orderId())) ? 1 : 0)
                + ("CONFIRMED".equals(orderStatus(second.orderId())) ? 1 : 0);
        int pendingOrders = ("PENDING".equals(orderStatus(first.orderId())) ? 1 : 0)
                + ("PENDING".equals(orderStatus(second.orderId())) ? 1 : 0);
        assertEquals(1, confirmedOrders);
        assertEquals(1, pendingOrders);
    }

    @Test
    void paymentHistoryShouldEnforceOwnershipAndReturnConsistentChronologicalOrderIncludingRefundedAt() {
        Catalog catalog = createCatalog(10.0, 2.0);
        ClientFixture owner = createClient(catalog.variant(), 2);
        ClientFixture otherClient = createClient(catalog.variant(), 1);

        authenticate(owner.user());
        assertTrue(paymentService.getOrderPayments(owner.orderId()).isEmpty());
        assertTrue(paymentService.getAdminOrderPayments(owner.orderId()).isEmpty());

        authenticate(otherClient.user());
        assertThrows(AccessDeniedException.class,
                () -> paymentService.getOrderPayments(owner.orderId()));

        authenticate(owner.user());
        PaymentResultResponseDTO rejected = paymentService.simulatePayment(
                owner.orderId(), new PaymentRequestDTO(false));
        PaymentResultResponseDTO approved = paymentService.simulatePayment(
                owner.orderId(), new PaymentRequestDTO(true));

        List<PaymentResponseDTO> ownerHistory = paymentService.getOrderPayments(owner.orderId());
        List<PaymentResponseDTO> adminHistory = paymentService.getAdminOrderPayments(owner.orderId());

        assertEquals(2, adminHistory.size());
        assertEquals(adminHistory, ownerHistory);
        assertEquals(approved.payment().id(), adminHistory.get(0).id());
        assertEquals(PaymentStatus.APPROVED, adminHistory.get(0).status());
        assertNull(adminHistory.get(0).refundedAt());
        assertEquals(rejected.payment().id(), adminHistory.get(1).id());
        assertEquals(PaymentStatus.REJECTED, adminHistory.get(1).status());
        assertNull(adminHistory.get(1).refundedAt());

        LocalDateTime refundedAt = LocalDateTime.of(2026, 12, 16, 12, 30, 0);
        jdbcTemplate.update(
                "UPDATE payments SET status = 'REFUNDED', refunded_at = ? WHERE id = ?",
                refundedAt, approved.payment().id());

        List<PaymentResponseDTO> adminRefundedHistory = paymentService.getAdminOrderPayments(owner.orderId());
        List<PaymentResponseDTO> ownerRefundedHistory = paymentService.getOrderPayments(owner.orderId());

        assertEquals(2, adminRefundedHistory.size());
        assertEquals(adminRefundedHistory, ownerRefundedHistory);
        assertEquals(approved.payment().id(), adminRefundedHistory.get(0).id());
        assertEquals(PaymentStatus.REFUNDED, adminRefundedHistory.get(0).status());
        assertNotNull(adminRefundedHistory.get(0).refundedAt());
        assertEquals(refundedAt, adminRefundedHistory.get(0).refundedAt());
        assertEquals(rejected.payment().id(), adminRefundedHistory.get(1).id());
        assertEquals(PaymentStatus.REJECTED, adminRefundedHistory.get(1).status());
        assertNull(adminRefundedHistory.get(1).refundedAt());
    }

    private List<String> runConcurrently(Callable<String> first, Callable<String> second)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<String> firstResult = executor.submit(() -> {
                start.await();
                return first.call();
            });
            Future<String> secondResult = executor.submit(() -> {
                start.await();
                return second.call();
            });
            start.countDown();
            return List.of(firstResult.get(30, TimeUnit.SECONDS),
                    secondResult.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private String attemptApproval(User user, Long orderId) {
        authenticate(user);
        try {
            PaymentResultResponseDTO result = paymentService.simulatePayment(
                    orderId, new PaymentRequestDTO(true));
            return result.orderStatus().name();
        } catch (ConflictException ex) {
            return "CONFLICT";
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Catalog createCatalog(double stock, double recipeQuantity) {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setName("Payment Category " + suffix);
        category.setDescription("Payment integration test category");
        categoryRepository.saveAndFlush(category);
        categoryIds.add(category.getId());

        Product product = new Product();
        product.setCategory(category);
        product.setName("Payment Product " + suffix);
        product.setDescription("Payment integration test product");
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

        Ingredient ingredient = new Ingredient();
        ingredient.setName("Payment Ingredient " + suffix);
        ingredient.setUnitOfMeasure(com.bluecake.enums.UnitOfMeasure.GRAM);
        ingredient.setStock(stock);
        ingredient.setActive(true);
        ingredientRepository.saveAndFlush(ingredient);
        ingredientIds.add(ingredient.getId());

        recipeService.addIngredient(variant.getId(),
                new RecipeDetailRequestDTO(ingredient.getId(), recipeQuantity));
        return new Catalog(variant, ingredient);
    }

    private ClientFixture createClient(ProductVariant variant, int quantity) {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setFirstName("Payment");
        user.setLastName("Client");
        user.setEmail("payment-" + suffix + "@example.com");
        user.setPassword("encoded-password");
        user.setPhone("3001234567");
        user.setRole(Role.CLIENT);
        userRepository.saveAndFlush(user);
        userIds.add(user.getId());

        Cart cart = new Cart();
        cart.setUser(user);
        cartRepository.saveAndFlush(cart);
        cartIds.add(cart.getId());

        CartItem item = new CartItem();
        item.setProductVariant(variant);
        item.setQuantity(quantity);
        cart.addItem(item);
        cartItemRepository.saveAndFlush(item);

        Address address = new Address();
        address.setUser(user);
        address.setStreetAddress("Calle 1 # 2-3");
        address.setNeighborhood("Centro");
        address.setCity("Cúcuta");
        address.setReference("Casa de prueba");
        addressRepository.saveAndFlush(address);
        addressIds.add(address.getId());

        authenticate(user);
        OrderResponseDTO order = orderService.createOrder(new CreateOrderRequestDTO(
                address.getId(),
                LocalDateTime.now(AddressService.BOGOTA_ZONE).plusDays(3).truncatedTo(ChronoUnit.SECONDS)));
        orderIds.add(order.id());
        return new ClientFixture(user, cart, order.id());
    }

    private void authenticate(User user) {
        AuthenticatedUser principal = AuthenticatedUser.from(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private double stockOf(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, ingredientId);
    }

    private int cartItemCount(Long cartId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE cart_id = ?", Integer.class, cartId);
    }

    private int paymentCount(Long orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payments WHERE order_id = ?", Integer.class, orderId);
    }

    private int approvedPaymentCount(Long orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payments WHERE order_id = ? AND status = 'APPROVED'",
                Integer.class, orderId);
    }

    private int movementCount(Long orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ingredient_movements WHERE order_id = ?", Integer.class, orderId);
    }

    private String orderStatus(Long orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM orders WHERE id = ?", String.class, orderId);
    }

    private record Catalog(ProductVariant variant, Ingredient ingredient) {
    }

    private record ClientFixture(User user, Cart cart, Long orderId) {
    }
}
