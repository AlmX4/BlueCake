package com.bluecake.service;

import com.bluecake.dto.report.ReportSummaryResponseDTO;
import com.bluecake.dto.report.TopProductResponseDTO;
import com.bluecake.entity.Category;
import com.bluecake.entity.Order;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.enums.Role;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ReportServiceIntegrationTest {

    private static final LocalDate RANGE_START = LocalDate.of(2019, 6, 10);
    private static final LocalDate RANGE_END = LocalDate.of(2019, 6, 15);

    @Autowired
    private ReportService reportService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository productVariantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> variantIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM order_items WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM payments WHERE order_id = ?", orderId);
        }
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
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
        variantIds.clear();
        productIds.clear();
        categoryIds.clear();
        userIds.clear();
    }

    @Test
    void shouldAggregateEffectiveSalesAndAllOrdersAccuratelyAgainstMysql() {
        ReportSummaryResponseDTO baselineFull = reportService.getSalesSummary(null, null);
        User client = createClient();

        // 1. DELIVERED + single APPROVED payment (includes delivery fee 5000.00 -> total 65000.00)
        Order deliveredApproved = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("60000.00"), new BigDecimal("5000.00"), new BigDecimal("65000.00"),
                LocalDateTime.of(2019, 6, 10, 9, 0, 0),
                LocalDateTime.of(2019, 6, 12, 14, 30, 0));
        insertPayment(deliveredApproved.getId(), new BigDecimal("65000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 10, 9, 5, 0), null);

        // 2. DELIVERED + REJECTED + APPROVED payments (must NOT double count total 85000.00)
        Order deliveredMultiAttempts = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("80000.00"), new BigDecimal("5000.00"), new BigDecimal("85000.00"),
                LocalDateTime.of(2019, 6, 11, 10, 0, 0),
                LocalDateTime.of(2019, 6, 13, 16, 0, 0));
        insertPayment(deliveredMultiAttempts.getId(), new BigDecimal("85000.00"),
                PaymentStatus.REJECTED, LocalDateTime.of(2019, 6, 11, 10, 1, 0), null);
        insertPayment(deliveredMultiAttempts.getId(), new BigDecimal("85000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 11, 10, 5, 0), null);

        // 3. DELIVERED with REFUNDED payment (excluded from totalSales, counted in totalOrders)
        Order deliveredRefunded = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("40000.00"), new BigDecimal("5000.00"), new BigDecimal("45000.00"),
                LocalDateTime.of(2019, 6, 12, 11, 0, 0),
                LocalDateTime.of(2019, 6, 14, 12, 0, 0));
        insertPayment(deliveredRefunded.getId(), new BigDecimal("45000.00"),
                PaymentStatus.REFUNDED, LocalDateTime.of(2019, 6, 12, 11, 5, 0),
                LocalDateTime.of(2019, 6, 12, 12, 0, 0));

        // 3b. DELIVERED with both an APPROVED payment and a separate REFUNDED payment (excluded by NOT EXISTS)
        Order deliveredApprovedAndRefunded = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("42000.00"), new BigDecimal("5000.00"), new BigDecimal("47000.00"),
                LocalDateTime.of(2019, 6, 12, 12, 0, 0),
                LocalDateTime.of(2019, 6, 14, 13, 0, 0));
        insertPayment(deliveredApprovedAndRefunded.getId(), new BigDecimal("47000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 12, 5, 0), null);
        insertPayment(deliveredApprovedAndRefunded.getId(), new BigDecimal("47000.00"),
                PaymentStatus.REFUNDED, LocalDateTime.of(2019, 6, 12, 12, 10, 0),
                LocalDateTime.of(2019, 6, 12, 12, 10, 0));

        // 4. DELIVERED with APPROVED payment that also has refundedAt set (excluded from totalSales)
        Order deliveredApprovedWithRefundedAt = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("35000.00"), new BigDecimal("5000.00"), new BigDecimal("40000.00"),
                LocalDateTime.of(2019, 6, 12, 13, 0, 0),
                LocalDateTime.of(2019, 6, 14, 15, 0, 0));
        insertPayment(deliveredApprovedWithRefundedAt.getId(), new BigDecimal("40000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 13, 5, 0),
                LocalDateTime.of(2019, 6, 12, 14, 0, 0));

        // 5. DELIVERED without any approved payment (only REJECTED -> excluded from totalSales)
        Order deliveredUnpaid = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("30000.00"), new BigDecimal("5000.00"), new BigDecimal("35000.00"),
                LocalDateTime.of(2019, 6, 12, 15, 0, 0),
                LocalDateTime.of(2019, 6, 14, 18, 0, 0));
        insertPayment(deliveredUnpaid.getId(), new BigDecimal("35000.00"),
                PaymentStatus.REJECTED, LocalDateTime.of(2019, 6, 12, 15, 5, 0), null);

        // 6-11. Non-delivered statuses (PENDING, CONFIRMED, IN_PREPARATION, READY, SHIPPED, CANCELLED)
        // All excluded from totalSales, all counted in totalOrders.
        createOrder(client, OrderStatus.PENDING,
                new BigDecimal("20000.00"), new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                LocalDateTime.of(2019, 6, 13, 8, 0, 0), null);

        Order confirmedOrder = createOrder(client, OrderStatus.CONFIRMED,
                new BigDecimal("20000.00"), new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                LocalDateTime.of(2019, 6, 13, 9, 0, 0), null);
        insertPayment(confirmedOrder.getId(), new BigDecimal("25000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 13, 9, 5, 0), null);

        Order inPrepOrder = createOrder(client, OrderStatus.IN_PREPARATION,
                new BigDecimal("20000.00"), new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                LocalDateTime.of(2019, 6, 13, 10, 0, 0), null);
        insertPayment(inPrepOrder.getId(), new BigDecimal("25000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 13, 10, 5, 0), null);

        Order readyOrder = createOrder(client, OrderStatus.READY,
                new BigDecimal("20000.00"), new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                LocalDateTime.of(2019, 6, 13, 11, 0, 0), null);
        insertPayment(readyOrder.getId(), new BigDecimal("25000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 13, 11, 5, 0), null);

        Order shippedOrder = createOrder(client, OrderStatus.SHIPPED,
                new BigDecimal("20000.00"), new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                LocalDateTime.of(2019, 6, 13, 12, 0, 0), null);
        insertPayment(shippedOrder.getId(), new BigDecimal("25000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 13, 12, 5, 0), null);

        Order cancelledOrder = createOrder(client, OrderStatus.CANCELLED,
                new BigDecimal("20000.00"), new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                LocalDateTime.of(2019, 6, 13, 13, 0, 0), null);
        insertPayment(cancelledOrder.getId(), new BigDecimal("25000.00"),
                PaymentStatus.REFUNDED, LocalDateTime.of(2019, 6, 13, 13, 5, 0),
                LocalDateTime.of(2019, 6, 13, 14, 0, 0));

        // Filtered query over isolated range [2019-06-10, 2019-06-15]:
        // Effective sales = 65000.00 + 85000.00 = 150000.00
        // Total orders = 12 (all 12 created inside range)
        ReportSummaryResponseDTO filtered = reportService.getSalesSummary(RANGE_START, RANGE_END);
        assertEquals(new BigDecimal("150000.00"), filtered.totalSales());
        assertEquals(12L, filtered.totalOrders());

        // Unfiltered full-history delta against baseline (pre-existing MySQL rows safe)
        ReportSummaryResponseDTO afterFull = reportService.getSalesSummary(null, null);
        assertEquals(new BigDecimal("150000.00"), afterFull.totalSales().subtract(baselineFull.totalSales()));
        assertEquals(12L, afterFull.totalOrders() - baselineFull.totalOrders());
    }

    @Test
    void shouldFilterSalesByDeliveredAtOrdersByCreatedAtAndRespectExactDayBoundaries() {
        ReportSummaryResponseDTO baselineEndBefore = reportService.getSalesSummary(null, LocalDate.of(2019, 6, 9));
        User client = createClient();

        // Cross-date order A: created BEFORE range (2019-06-08), delivered INSIDE range (2019-06-10 00:00:00)
        // -> Included in totalSales (deliveredAt == start boundary), EXCLUDED from totalOrders
        Order createdBeforeDeliveredAtStart = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 8, 12, 0, 0),
                LocalDateTime.of(2019, 6, 10, 0, 0, 0));
        insertPayment(createdBeforeDeliveredAtStart.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 8, 12, 5, 0), null);

        // Cross-date order B: created INSIDE range (2019-06-10 00:00:00), delivered AFTER range (2019-06-16 00:00:00)
        // -> EXCLUDED from totalSales (deliveredAt == next-day exclusive boundary), INCLUDED in totalOrders
        Order createdAtStartDeliveredAtNextDay = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("70000.00"), new BigDecimal("5000.00"), new BigDecimal("75000.00"),
                LocalDateTime.of(2019, 6, 10, 0, 0, 0),
                LocalDateTime.of(2019, 6, 16, 0, 0, 0));
        insertPayment(createdAtStartDeliveredAtNextDay.getId(), new BigDecimal("75000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 10, 0, 5, 0), null);

        // End-of-day boundary order C: created & delivered at 2019-06-15 23:59:59
        // -> INCLUDED in both totalSales and totalOrders
        Order endOfDayOrder = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("40000.00"), new BigDecimal("5000.00"), new BigDecimal("45000.00"),
                LocalDateTime.of(2019, 6, 15, 23, 59, 59),
                LocalDateTime.of(2019, 6, 15, 23, 59, 59));
        insertPayment(endOfDayOrder.getId(), new BigDecimal("45000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 15, 23, 59, 59), null);

        // Next-day boundary order D: created at 2019-06-16 00:00:00, delivered at 2019-06-16 10:00:00
        // -> EXCLUDED from both totalSales and totalOrders for [2019-06-10, 2019-06-15]
        Order nextDayOrder = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("90000.00"), new BigDecimal("5000.00"), new BigDecimal("95000.00"),
                LocalDateTime.of(2019, 6, 16, 0, 0, 0),
                LocalDateTime.of(2019, 6, 16, 10, 0, 0));
        insertPayment(nextDayOrder.getId(), new BigDecimal("95000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 16, 0, 5, 0), null);

        // Range [2019-06-10, 2019-06-15]:
        // totalSales = A (55000.00) + C (45000.00) = 100000.00
        // totalOrders = B + C = 2
        ReportSummaryResponseDTO fullRange = reportService.getSalesSummary(RANGE_START, RANGE_END);
        assertEquals(new BigDecimal("100000.00"), fullRange.totalSales());
        assertEquals(2L, fullRange.totalOrders());

        // Single-day boundary check on 2019-06-15: only C
        ReportSummaryResponseDTO endDayOnly = reportService.getSalesSummary(RANGE_END, RANGE_END);
        assertEquals(new BigDecimal("45000.00"), endDayOnly.totalSales());
        assertEquals(1L, endDayOnly.totalOrders());

        // Partial filter: only endDate = 2019-06-09 (baseline-delta safe:
        // only order A was created on 2019-06-08 and none delivered <= 2019-06-09)
        ReportSummaryResponseDTO onlyEndBefore = reportService.getSalesSummary(null, LocalDate.of(2019, 6, 9));
        ReportSummaryResponseDTO emptyOlderRange = reportService.getSalesSummary(
                LocalDate.of(2018, 1, 1), LocalDate.of(2018, 1, 31));
        assertEquals(new BigDecimal("0.00"), emptyOlderRange.totalSales());
        assertEquals(0L, emptyOlderRange.totalOrders());
        assertEquals(new BigDecimal("0.00"), onlyEndBefore.totalSales().subtract(baselineEndBefore.totalSales()));
        assertEquals(1L, onlyEndBefore.totalOrders() - baselineEndBefore.totalOrders());

        // Partial filter: only startDate = 2019-06-16 (delta vs baseline from 2019-06-16 onward)
        // Wait: compare 2019-06-16 single day to isolate from any future rows in MySQL
        ReportSummaryResponseDTO nextDayOnly = reportService.getSalesSummary(
                LocalDate.of(2019, 6, 16), LocalDate.of(2019, 6, 16));
        assertEquals(new BigDecimal("170000.00"), nextDayOnly.totalSales()); // B (75000) + D (95000)
        assertEquals(1L, nextDayOnly.totalOrders()); // D
    }

    @Test
    void shouldHandleOnlyStartDateFilterUsingBaselineDelta() {
        LocalDate start = LocalDate.of(2019, 6, 12);
        ReportSummaryResponseDTO baseline = reportService.getSalesSummary(start, null);

        User client = createClient();
        Order order = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 10, 0, 0),
                LocalDateTime.of(2019, 6, 12, 15, 0, 0));
        insertPayment(order.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 10, 5, 0), null);

        ReportSummaryResponseDTO after = reportService.getSalesSummary(start, null);
        assertEquals(new BigDecimal("55000.00"), after.totalSales().subtract(baseline.totalSales()));
        assertEquals(1L, after.totalOrders() - baseline.totalOrders());
    }

    @Test
    void shouldExcludeDeliveredOrderWithNullDeliveredAtFromUnfilteredSalesWhileCountingOrder() {
        ReportSummaryResponseDTO baseline = reportService.getSalesSummary(null, null);

        User client = createClient();
        Order deliveredWithoutTimestamp = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 10, 0, 0),
                null);
        insertPayment(deliveredWithoutTimestamp.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 10, 5, 0), null);

        ReportSummaryResponseDTO after = reportService.getSalesSummary(null, null);
        assertEquals(new BigDecimal("0.00"), after.totalSales().subtract(baseline.totalSales()));
        assertEquals(1L, after.totalOrders() - baseline.totalOrders());
    }

    @Test
    void shouldIncludeOrderOnMaxMysqlDate99991231WithoutOverflow() {
        LocalDate maxDate = LocalDate.of(9999, 12, 31);
        ReportSummaryResponseDTO baselineOnlyEnd = reportService.getSalesSummary(null, maxDate);
        ReportSummaryResponseDTO baselineExactDay = reportService.getSalesSummary(maxDate, maxDate);

        User client = createClient();
        Order maxDateOrder = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("70000.00"), new BigDecimal("5000.00"), new BigDecimal("75000.00"),
                LocalDateTime.of(9999, 12, 31, 12, 0, 0),
                LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        insertPayment(maxDateOrder.getId(), new BigDecimal("75000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(9999, 12, 31, 12, 5, 0), null);

        ReportSummaryResponseDTO afterExactDay = reportService.getSalesSummary(maxDate, maxDate);
        assertEquals(new BigDecimal("75000.00"), afterExactDay.totalSales().subtract(baselineExactDay.totalSales()));
        assertEquals(1L, afterExactDay.totalOrders() - baselineExactDay.totalOrders());

        ReportSummaryResponseDTO afterOnlyEnd = reportService.getSalesSummary(null, maxDate);
        assertEquals(new BigDecimal("75000.00"), afterOnlyEnd.totalSales().subtract(baselineOnlyEnd.totalSales()));
        assertEquals(1L, afterOnlyEnd.totalOrders() - baselineOnlyEnd.totalOrders());
    }

    @Test
    void shouldRankTopProductsGroupingVariantsUsingCurrentNameIncludingInactiveAndRespectingLimitAndTieBreak() {
        User client = createClient();
        Category category = createCategory();

        // Products created sequentially so productId order is p1 < p2 < p3 < p4 < p5 < p6 < pExcluded
        Product p1 = createProduct(category, "Torta Chocolate Actual", true);
        ProductVariant p1Small = createVariant(p1, "Personal", "Chocolate", true);
        ProductVariant p1Large = createVariant(p1, "Familiar", "Chocolate", true);

        Product p2Inactive = createProduct(category, "Cheesecake Inactivo", false);
        ProductVariant p2VariantInactive = createVariant(p2Inactive, "Mediana", "Fresa", false);

        Product p3TieFirst = createProduct(category, "Red Velvet Empate A", true);
        ProductVariant p3Variant = createVariant(p3TieFirst, "Mediana", "Red Velvet", true);

        Product p4TieSecond = createProduct(category, "Red Velvet Empate B", true);
        ProductVariant p4Variant = createVariant(p4TieSecond, "Mediana", "Vainilla", true);

        Product p5Fifth = createProduct(category, "Tres Leches Quinto", true);
        ProductVariant p5Variant = createVariant(p5Fifth, "Personal", "Tradicional", true);

        Product p6Sixth = createProduct(category, "Brownie Sexto Excluido", true);
        ProductVariant p6Variant = createVariant(p6Sixth, "Caja x6", "Chocolate", true);

        Product pExcluded = createProduct(category, "Producto Solo Pedidos Invalidos", true);
        ProductVariant pExcludedVariant = createVariant(pExcluded, "Unica", "Limon", true);

        // Order 1: DELIVERED + APPROVED, groups 2 variants of p1 in the SAME order,
        // with outdated historical snapshot name in order_items.product_name -> +7 units for p1
        Order order1 = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("100000.00"), new BigDecimal("5000.00"), new BigDecimal("105000.00"),
                LocalDateTime.of(2019, 6, 10, 9, 0, 0),
                LocalDateTime.of(2019, 6, 11, 14, 0, 0));
        insertPayment(order1.getId(), new BigDecimal("105000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 10, 9, 5, 0), null);
        insertOrderItem(order1.getId(), p1Small.getId(), "Torta Chocolate Nombre Viejo", "Personal", "Chocolate", 4,
                new BigDecimal("15000.00"));
        insertOrderItem(order1.getId(), p1Large.getId(), "Torta Chocolate Nombre Viejo", "Familiar", "Chocolate", 3,
                new BigDecimal("20000.00"));

        // Order 2: DELIVERED + REJECTED + APPROVED (multiple payment attempts -> must NOT duplicate units)
        // Adds +5 units to p1 across orders -> p1 total = 12
        Order order2 = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("75000.00"), new BigDecimal("5000.00"), new BigDecimal("80000.00"),
                LocalDateTime.of(2019, 6, 11, 10, 0, 0),
                LocalDateTime.of(2019, 6, 12, 16, 0, 0));
        insertPayment(order2.getId(), new BigDecimal("80000.00"),
                PaymentStatus.REJECTED, LocalDateTime.of(2019, 6, 11, 10, 1, 0), null);
        insertPayment(order2.getId(), new BigDecimal("80000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 11, 10, 5, 0), null);
        insertOrderItem(order2.getId(), p1Small.getId(), "Nombre Antiguo 2", "Personal", "Chocolate", 5,
                new BigDecimal("15000.00"));

        // Order 3: DELIVERED + APPROVED for inactive product & inactive variant -> p2 total = 10
        Order order3 = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("120000.00"), new BigDecimal("5000.00"), new BigDecimal("125000.00"),
                LocalDateTime.of(2019, 6, 11, 12, 0, 0),
                LocalDateTime.of(2019, 6, 12, 18, 0, 0));
        insertPayment(order3.getId(), new BigDecimal("125000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 11, 12, 5, 0), null);
        insertOrderItem(order3.getId(), p2VariantInactive.getId(), "Cheesecake Inactivo", "Mediana", "Fresa", 10,
                new BigDecimal("12000.00"));

        // Order 4: Tie at 8 units between p3 and p4 (p3.id < p4.id => p3 must appear before p4)
        Order order4 = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("160000.00"), new BigDecimal("5000.00"), new BigDecimal("165000.00"),
                LocalDateTime.of(2019, 6, 12, 9, 0, 0),
                LocalDateTime.of(2019, 6, 13, 15, 0, 0));
        insertPayment(order4.getId(), new BigDecimal("165000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 9, 5, 0), null);
        insertOrderItem(order4.getId(), p4Variant.getId(), "Red Velvet Empate B", "Mediana", "Vainilla", 8,
                new BigDecimal("10000.00"));
        insertOrderItem(order4.getId(), p3Variant.getId(), "Red Velvet Empate A", "Mediana", "Red Velvet", 8,
                new BigDecimal("10000.00"));

        // Order 5: 5th product (6 units) and 6th product (4 units, must be truncated by max 5)
        Order order5 = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("100000.00"), new BigDecimal("5000.00"), new BigDecimal("105000.00"),
                LocalDateTime.of(2019, 6, 13, 9, 0, 0),
                LocalDateTime.of(2019, 6, 14, 15, 0, 0));
        insertPayment(order5.getId(), new BigDecimal("105000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 13, 9, 5, 0), null);
        insertOrderItem(order5.getId(), p5Variant.getId(), "Tres Leches Quinto", "Personal", "Tradicional", 6,
                new BigDecimal("10000.00"));
        insertOrderItem(order5.getId(), p6Variant.getId(), "Brownie Sexto Excluido", "Caja x6", "Chocolate", 4,
                new BigDecimal("10000.00"));

        // Excluded orders containing huge quantities of pExcluded (must NEVER appear):
        // a) DELIVERED + REFUNDED
        Order delRefunded = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 10, 0, 0),
                LocalDateTime.of(2019, 6, 14, 10, 0, 0));
        insertPayment(delRefunded.getId(), new BigDecimal("55000.00"),
                PaymentStatus.REFUNDED, LocalDateTime.of(2019, 6, 12, 10, 5, 0),
                LocalDateTime.of(2019, 6, 12, 11, 0, 0));
        insertOrderItem(delRefunded.getId(), pExcludedVariant.getId(), pExcluded.getName(), "Unica", "Limon", 50,
                new BigDecimal("1000.00"));

        // b) DELIVERED + APPROVED + separate REFUNDED payment
        Order delApprovedAndRefunded = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 11, 0, 0),
                LocalDateTime.of(2019, 6, 14, 11, 0, 0));
        insertPayment(delApprovedAndRefunded.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 11, 5, 0), null);
        insertPayment(delApprovedAndRefunded.getId(), new BigDecimal("55000.00"),
                PaymentStatus.REFUNDED, LocalDateTime.of(2019, 6, 12, 11, 10, 0),
                LocalDateTime.of(2019, 6, 12, 11, 10, 0));
        insertOrderItem(delApprovedAndRefunded.getId(), pExcludedVariant.getId(), pExcluded.getName(), "Unica",
                "Limon", 50, new BigDecimal("1000.00"));

        // c) DELIVERED + APPROVED with refundedAt != null
        Order delApprovedWithRefundedAt = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 12, 0, 0),
                LocalDateTime.of(2019, 6, 14, 12, 0, 0));
        insertPayment(delApprovedWithRefundedAt.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 12, 5, 0),
                LocalDateTime.of(2019, 6, 12, 13, 0, 0));
        insertOrderItem(delApprovedWithRefundedAt.getId(), pExcludedVariant.getId(), pExcluded.getName(), "Unica",
                "Limon", 50, new BigDecimal("1000.00"));

        // d) DELIVERED + REJECTED-only payment
        Order delRejectedOnly = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 13, 0, 0),
                LocalDateTime.of(2019, 6, 14, 13, 0, 0));
        insertPayment(delRejectedOnly.getId(), new BigDecimal("55000.00"),
                PaymentStatus.REJECTED, LocalDateTime.of(2019, 6, 12, 13, 5, 0), null);
        insertOrderItem(delRejectedOnly.getId(), pExcludedVariant.getId(), pExcluded.getName(), "Unica", "Limon", 50,
                new BigDecimal("1000.00"));

        // e) Non-DELIVERED statuses: PENDING, CONFIRMED, IN_PREPARATION, READY, SHIPPED, CANCELLED
        for (OrderStatus nonDelivered : List.of(
                OrderStatus.PENDING,
                OrderStatus.CONFIRMED,
                OrderStatus.IN_PREPARATION,
                OrderStatus.READY,
                OrderStatus.SHIPPED,
                OrderStatus.CANCELLED)) {
            Order nonDeliveredOrder = createOrder(
                    client, nonDelivered,
                    new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                    LocalDateTime.of(2019, 6, 13, 10, 0, 0),
                    null);
            if (nonDelivered != OrderStatus.PENDING) {
                PaymentStatus payStatus = nonDelivered == OrderStatus.CANCELLED
                        ? PaymentStatus.REFUNDED
                        : PaymentStatus.APPROVED;
                LocalDateTime refundedAt = nonDelivered == OrderStatus.CANCELLED
                        ? LocalDateTime.of(2019, 6, 13, 11, 0, 0)
                        : null;
                insertPayment(nonDeliveredOrder.getId(), new BigDecimal("55000.00"),
                        payStatus, LocalDateTime.of(2019, 6, 13, 10, 5, 0), refundedAt);
            }
            insertOrderItem(nonDeliveredOrder.getId(), pExcludedVariant.getId(), pExcluded.getName(), "Unica",
                    "Limon", 50, new BigDecimal("1000.00"));
        }

        List<TopProductResponseDTO> result = reportService.getTopProducts(RANGE_START, RANGE_END);

        assertEquals(5, result.size());
        assertEquals(new TopProductResponseDTO(p1.getId(), "Torta Chocolate Actual", 12L), result.get(0));
        assertEquals(new TopProductResponseDTO(p2Inactive.getId(), "Cheesecake Inactivo", 10L), result.get(1));
        assertEquals(new TopProductResponseDTO(p3TieFirst.getId(), "Red Velvet Empate A", 8L), result.get(2));
        assertEquals(new TopProductResponseDTO(p4TieSecond.getId(), "Red Velvet Empate B", 8L), result.get(3));
        assertEquals(new TopProductResponseDTO(p5Fifth.getId(), "Tres Leches Quinto", 6L), result.get(4));
    }

    @Test
    void shouldFilterTopProductsStrictlyByDeliveredAtExactDayBoundariesAndReturnEmptyListWhenNoData() {
        User client = createClient();
        Category category = createCategory();

        Product prodStart = createProduct(category, "Producto Inicio Dia", true);
        ProductVariant varStart = createVariant(prodStart, "Unica", "Vainilla", true);

        Product prodEndOfDay = createProduct(category, "Producto Fin Dia", true);
        ProductVariant varEndOfDay = createVariant(prodEndOfDay, "Unica", "Chocolate", true);

        Product prodNextDay = createProduct(category, "Producto Dia Siguiente", true);
        ProductVariant varNextDay = createVariant(prodNextDay, "Unica", "Fresa", true);

        // Created BEFORE range (2019-06-08), delivered AT exact start boundary (2019-06-10 00:00:00) -> INCLUDED
        Order startBoundary = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 8, 12, 0, 0),
                LocalDateTime.of(2019, 6, 10, 0, 0, 0));
        insertPayment(startBoundary.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 8, 12, 5, 0), null);
        insertOrderItem(startBoundary.getId(), varStart.getId(), prodStart.getName(), "Unica", "Vainilla", 5,
                new BigDecimal("10000.00"));

        // Created INSIDE range (2019-06-10), delivered AT exact next-day exclusive boundary (2019-06-16 00:00:00)
        // -> EXCLUDED from [2019-06-10, 2019-06-15], INCLUDED in [2019-06-16, 2019-06-16]
        Order nextDayExclusive = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("90000.00"), new BigDecimal("5000.00"), new BigDecimal("95000.00"),
                LocalDateTime.of(2019, 6, 10, 0, 0, 0),
                LocalDateTime.of(2019, 6, 16, 0, 0, 0));
        insertPayment(nextDayExclusive.getId(), new BigDecimal("95000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 10, 0, 5, 0), null);
        insertOrderItem(nextDayExclusive.getId(), varNextDay.getId(), prodNextDay.getName(), "Unica", "Fresa", 9,
                new BigDecimal("10000.00"));

        // Delivered at 2019-06-15 23:59:59 -> INCLUDED in [2019-06-10, 2019-06-15] and [2019-06-15, 2019-06-15]
        Order endOfDay = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("70000.00"), new BigDecimal("5000.00"), new BigDecimal("75000.00"),
                LocalDateTime.of(2019, 6, 15, 20, 0, 0),
                LocalDateTime.of(2019, 6, 15, 23, 59, 59));
        insertPayment(endOfDay.getId(), new BigDecimal("75000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 15, 20, 5, 0), null);
        insertOrderItem(endOfDay.getId(), varEndOfDay.getId(), prodEndOfDay.getName(), "Unica", "Chocolate", 7,
                new BigDecimal("10000.00"));

        List<TopProductResponseDTO> fullRange = reportService.getTopProducts(RANGE_START, RANGE_END);
        assertEquals(List.of(
                new TopProductResponseDTO(prodEndOfDay.getId(), "Producto Fin Dia", 7L),
                new TopProductResponseDTO(prodStart.getId(), "Producto Inicio Dia", 5L)
        ), fullRange);

        List<TopProductResponseDTO> lastDayOnly = reportService.getTopProducts(RANGE_END, RANGE_END);
        assertEquals(List.of(
                new TopProductResponseDTO(prodEndOfDay.getId(), "Producto Fin Dia", 7L)
        ), lastDayOnly);

        List<TopProductResponseDTO> nextDayOnly = reportService.getTopProducts(
                LocalDate.of(2019, 6, 16), LocalDate.of(2019, 6, 16));
        assertEquals(List.of(
                new TopProductResponseDTO(prodNextDay.getId(), "Producto Dia Siguiente", 9L)
        ), nextDayOnly);

        List<TopProductResponseDTO> emptyRange = reportService.getTopProducts(
                LocalDate.of(2018, 1, 1), LocalDate.of(2018, 1, 31));
        assertTrue(emptyRange.isEmpty());
    }

    @Test
    void shouldExcludeDeliveredOrderWithNullDeliveredAtFromUnfilteredTopProducts() {
        User client = createClient();
        Category category = createCategory();

        Product nullDeliveredProduct = createProduct(category, "Producto Sin DeliveredAt", true);
        ProductVariant nullDeliveredVariant = createVariant(nullDeliveredProduct, "Unica", "Nuez", true);

        Product validDeliveredProduct = createProduct(category, "Producto Con DeliveredAt", true);
        ProductVariant validDeliveredVariant = createVariant(validDeliveredProduct, "Unica", "Cafe", true);

        // Huge quantity (999_999) with deliveredAt = null -> MUST be excluded even with (null, null)
        Order withoutDeliveredAt = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 10, 0, 0),
                null);
        insertPayment(withoutDeliveredAt.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 10, 5, 0), null);
        insertOrderItem(withoutDeliveredAt.getId(), nullDeliveredVariant.getId(), nullDeliveredProduct.getName(),
                "Unica", "Nuez", 999_999, new BigDecimal("1000.00"));

        // Valid delivered product with 888_888 units -> MUST appear as #1 in unfiltered top products
        Order withDeliveredAt = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("50000.00"), new BigDecimal("5000.00"), new BigDecimal("55000.00"),
                LocalDateTime.of(2019, 6, 12, 10, 0, 0),
                LocalDateTime.of(2019, 6, 12, 15, 0, 0));
        insertPayment(withDeliveredAt.getId(), new BigDecimal("55000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(2019, 6, 12, 10, 5, 0), null);
        insertOrderItem(withDeliveredAt.getId(), validDeliveredVariant.getId(), validDeliveredProduct.getName(),
                "Unica", "Cafe", 888_888, new BigDecimal("1000.00"));

        List<TopProductResponseDTO> unfiltered = reportService.getTopProducts(null, null);

        assertTrue(unfiltered.stream().noneMatch(item -> item.productId().equals(nullDeliveredProduct.getId())));
        assertEquals(
                new TopProductResponseDTO(validDeliveredProduct.getId(), "Producto Con DeliveredAt", 888_888L),
                unfiltered.get(0));
    }

    @Test
    void shouldIncludeTopProductsOnMaxMysqlDate99991231WithoutOverflow() {
        LocalDate maxDate = LocalDate.of(9999, 12, 31);
        User client = createClient();
        Category category = createCategory();

        Product maxDateProduct = createProduct(category, "Producto Fecha Maxima", true);
        ProductVariant maxDateVariant = createVariant(maxDateProduct, "Unica", "Maracuya", true);

        Order maxDateOrder = createOrder(
                client, OrderStatus.DELIVERED,
                new BigDecimal("70000.00"), new BigDecimal("5000.00"), new BigDecimal("75000.00"),
                LocalDateTime.of(9999, 12, 31, 12, 0, 0),
                LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        insertPayment(maxDateOrder.getId(), new BigDecimal("75000.00"),
                PaymentStatus.APPROVED, LocalDateTime.of(9999, 12, 31, 12, 5, 0), null);
        insertOrderItem(maxDateOrder.getId(), maxDateVariant.getId(), maxDateProduct.getName(),
                "Unica", "Maracuya", 900_000, new BigDecimal("1000.00"));

        TopProductResponseDTO expected = new TopProductResponseDTO(
                maxDateProduct.getId(), "Producto Fecha Maxima", 900_000L);

        List<TopProductResponseDTO> exactDay = reportService.getTopProducts(maxDate, maxDate);
        assertEquals(List.of(expected), exactDay);

        List<TopProductResponseDTO> onlyMaxEnd = reportService.getTopProducts(null, maxDate);
        assertTrue(onlyMaxEnd.contains(expected));
    }

    private Category createCategory() {
        Category category = new Category();
        category.setName("ReportCat-" + UUID.randomUUID());
        category.setDescription("Temporary test category");
        categoryRepository.saveAndFlush(category);
        categoryIds.add(category.getId());
        return category;
    }

    private Product createProduct(Category category, String name, boolean active) {
        Product product = new Product();
        product.setCategory(category);
        product.setName(name);
        product.setDescription("Temporary test product");
        product.setImageUrl("https://example.test/product.jpg");
        product.setActive(active);
        productRepository.saveAndFlush(product);
        productIds.add(product.getId());
        return product;
    }

    private ProductVariant createVariant(Product product, String size, String flavor, boolean active) {
        ProductVariant variant = new ProductVariant();
        product.addVariant(variant);
        variant.setSize(size);
        variant.setFlavor(flavor);
        variant.setPrice(new BigDecimal("15000.00"));
        variant.setFinishedStock(0);
        variant.setActive(active);
        productVariantRepository.saveAndFlush(variant);
        variantIds.add(variant.getId());
        return variant;
    }

    private void insertOrderItem(
            Long orderId,
            Long productVariantId,
            String historicalProductName,
            String size,
            String flavor,
            int quantity,
            BigDecimal unitPrice) {
        jdbcTemplate.update(
                """
                INSERT INTO order_items
                    (order_id, product_variant_id, product_name, size, flavor, quantity, unit_price)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                orderId,
                productVariantId,
                historicalProductName,
                size,
                flavor,
                quantity,
                unitPrice
        );
    }

    private User createClient() {
        User user = new User();
        user.setFirstName("Report");
        user.setLastName("Test");
        user.setEmail("report-" + UUID.randomUUID() + "@example.com");
        user.setPassword("$2a$10$dummyEncodedPasswordHashForTest012345678901234567890");
        user.setPhone("3001234567");
        user.setRole(Role.CLIENT);
        userRepository.saveAndFlush(user);
        userIds.add(user.getId());
        return user;
    }

    private Order createOrder(
            User user,
            OrderStatus status,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal total,
            LocalDateTime createdAt,
            LocalDateTime deliveredAt) {
        Order order = new Order();
        order.setUser(user);
        order.setStatus(status);
        order.setSubtotal(subtotal);
        order.setDeliveryFee(deliveryFee);
        order.setTotal(total);
        order.setCreatedAt(createdAt);
        LocalDateTime deliveryDate = createdAt.getYear() >= 9999 ? createdAt : createdAt.plusDays(3);
        order.setDeliveryDate(deliveryDate);
        order.setDeliveredAt(deliveredAt);
        order.setRecipientName("Report Recipient");
        order.setRecipientPhone("3001234567");
        order.setDeliveryAddress("Calle 10 # 3-25");
        order.setDeliveryNeighborhood("Centro");
        order.setDeliveryCity("Cúcuta");
        orderRepository.saveAndFlush(order);
        orderIds.add(order.getId());
        return order;
    }

    private void insertPayment(
            Long orderId,
            BigDecimal amount,
            PaymentStatus status,
            LocalDateTime createdAt,
            LocalDateTime refundedAt) {
        jdbcTemplate.update(
                "INSERT INTO payments (order_id, amount, status, created_at, refunded_at) VALUES (?, ?, ?, ?, ?)",
                orderId,
                amount,
                status.name(),
                Timestamp.valueOf(createdAt),
                refundedAt != null ? Timestamp.valueOf(refundedAt) : null
        );
    }
}
