package com.bluecake.service;

import com.bluecake.dto.report.ReportSummaryResponseDTO;
import com.bluecake.entity.Order;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.enums.Role;
import com.bluecake.repository.OrderRepository;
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
    private JdbcTemplate jdbcTemplate;

    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM payments WHERE order_id = ?", orderId);
        }
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        orderIds.clear();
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
