package com.bluecake.service;

import com.bluecake.dto.payment.PaymentRequestDTO;
import com.bluecake.dto.payment.PaymentResponseDTO;
import com.bluecake.dto.payment.PaymentResultResponseDTO;
import com.bluecake.entity.Order;
import com.bluecake.entity.Payment;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.PaymentRepository;
import com.bluecake.security.CurrentUserProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private AddressService addressService;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private OrderService orderService;

    @InjectMocks
    private PaymentService paymentService;

    @BeforeEach
    void stubPaymentPersistence() {
        lenient().when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenAnswer(invocation -> {
                    Payment payment = invocation.getArgument(0);
                    ReflectionTestUtils.setField(payment, "id", 50L);
                    return payment;
                });
    }

    @Test
    void rejectedPaymentShouldStayPendingWithoutConfirming() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        PaymentResultResponseDTO result = paymentService.simulatePayment(
                1L, new PaymentRequestDTO(false));

        assertEquals(PaymentStatus.REJECTED, result.payment().status());
        assertEquals(OrderStatus.PENDING, result.orderStatus());
        assertEquals(new BigDecimal("55000.00"), result.payment().amount());
        assertEquals(1L, result.payment().orderId());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(orderService, never()).confirmPurchase(any(), any());
    }

    @Test
    void approvedPaymentShouldConfirmOrderAndRecordApprovedAttempt() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.existsByOrderIdAndStatus(1L, PaymentStatus.APPROVED)).thenReturn(false);
        doAnswer(invocation -> {
            order.setStatus(OrderStatus.CONFIRMED);
            return null;
        }).when(orderService).confirmPurchase(eq(order), any(LocalDateTime.class));

        PaymentResultResponseDTO result = paymentService.simulatePayment(
                1L, new PaymentRequestDTO(true));

        assertEquals(PaymentStatus.APPROVED, result.payment().status());
        assertEquals(OrderStatus.CONFIRMED, result.orderStatus());
        assertEquals(new BigDecimal("55000.00"), result.payment().amount());
        verify(orderService).confirmPurchase(eq(order), any(LocalDateTime.class));
    }

    @Test
    void paymentAmountShouldComeFromOrderTotal() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        order.setTotal(new BigDecimal("123456.78"));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        PaymentResultResponseDTO result = paymentService.simulatePayment(
                1L, new PaymentRequestDTO(false));

        assertEquals(new BigDecimal("123456.78"), result.payment().amount());
    }

    @Test
    void paymentForAnotherClientShouldBeForbidden() {
        Order order = buildOrder(1L, 20L, OrderStatus.PENDING);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        doThrow(new AccessDeniedException("Access denied: insufficient permissions"))
                .when(currentUserProvider).assertOwner(20L);

        assertThrows(AccessDeniedException.class,
                () -> paymentService.simulatePayment(1L, new PaymentRequestDTO(true)));
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void paymentForMissingOrderShouldReturnNotFound() {
        when(orderRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> paymentService.simulatePayment(99L, new PaymentRequestDTO(true)));
    }

    @Test
    void paymentForNonPendingOrderShouldBeRejected() {
        Order order = buildOrder(1L, 10L, OrderStatus.CONFIRMED);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        assertThrows(ConflictException.class,
                () -> paymentService.simulatePayment(1L, new PaymentRequestDTO(true)));
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void expiredDeliveryWindowShouldRejectBothApprovedAndRejectedAttempts() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        doThrow(new ConflictException("Delivery date must be at least 48 hours before confirmation"))
                .when(addressService).validateDeliveryDateForConfirmation(any(), any());

        assertThrows(ConflictException.class,
                () -> paymentService.simulatePayment(1L, new PaymentRequestDTO(false)));
        assertThrows(ConflictException.class,
                () -> paymentService.simulatePayment(1L, new PaymentRequestDTO(true)));
        verify(paymentRepository, never()).saveAndFlush(any());
        verify(orderService, never()).confirmPurchase(any(), any());
    }

    @Test
    void duplicateApprovedPaymentShouldBeRejected() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.existsByOrderIdAndStatus(1L, PaymentStatus.APPROVED)).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> paymentService.simulatePayment(1L, new PaymentRequestDTO(true)));
        verify(orderService, never()).confirmPurchase(any(), any());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void missingApprovedFlagShouldBeBadRequest() {
        assertThrows(BadRequestException.class,
                () -> paymentService.simulatePayment(1L, new PaymentRequestDTO(null)));
        assertThrows(BadRequestException.class,
                () -> paymentService.simulatePayment(1L, null));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void getOrderPaymentsShouldReturnOwnAttempts() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        Payment payment = buildPayment(50L, order, PaymentStatus.REJECTED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(1L))
                .thenReturn(List.of(payment));

        List<PaymentResponseDTO> result = paymentService.getOrderPayments(1L);

        assertEquals(1, result.size());
        assertEquals(50L, result.get(0).id());
        assertEquals(1L, result.get(0).orderId());
        assertEquals(PaymentStatus.REJECTED, result.get(0).status());
        verify(currentUserProvider).assertOwner(10L);
    }

    @Test
    void getOrderPaymentsForAnotherClientShouldBeForbidden() {
        Order order = buildOrder(1L, 20L, OrderStatus.PENDING);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        doThrow(new AccessDeniedException("Access denied: insufficient permissions"))
                .when(currentUserProvider).assertOwner(20L);

        assertThrows(AccessDeniedException.class, () -> paymentService.getOrderPayments(1L));
        verify(paymentRepository, never()).findByOrderIdOrderByCreatedAtDescIdDesc(any());
    }

    @Test
    void getOrderPaymentsForMissingOrderShouldReturnNotFound() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> paymentService.getOrderPayments(99L));
    }

    @Test
    void getOrderPaymentsShouldReturnEmptyListWhenNoAttemptsExist() {
        Order order = buildOrder(1L, 10L, OrderStatus.PENDING);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(List.of());

        List<PaymentResponseDTO> result = paymentService.getOrderPayments(1L);

        assertTrue(result.isEmpty());
        verify(currentUserProvider).assertOwner(10L);
    }

    @Test
    void getOrderPaymentsShouldIncludeRefundedAtForRefundedPayment() {
        Order order = buildOrder(1L, 10L, OrderStatus.CANCELLED);
        LocalDateTime refundedAt = LocalDateTime.of(2026, 12, 15, 11, 30);
        Payment refunded = buildPayment(52L, order, PaymentStatus.REFUNDED);
        refunded.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 10));
        refunded.setRefundedAt(refundedAt);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(List.of(refunded));

        List<PaymentResponseDTO> result = paymentService.getOrderPayments(1L);

        assertEquals(1, result.size());
        assertEquals(52L, result.get(0).id());
        assertEquals(PaymentStatus.REFUNDED, result.get(0).status());
        assertEquals(refundedAt, result.get(0).refundedAt());
        verify(currentUserProvider).assertOwner(10L);
    }

    @Test
    void getOrderPaymentsShouldRejectInvalidOrderId() {
        assertThrows(BadRequestException.class, () -> paymentService.getOrderPayments(null));
        assertThrows(BadRequestException.class, () -> paymentService.getOrderPayments(0L));
        assertThrows(BadRequestException.class, () -> paymentService.getOrderPayments(-5L));
        verifyNoInteractions(orderRepository, paymentRepository, currentUserProvider);
    }

    @Test
    void getAdminOrderPaymentsShouldReturnEmptyListWhenNoAttemptsExist() {
        when(orderRepository.existsById(1L)).thenReturn(true);
        when(paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(List.of());

        List<PaymentResponseDTO> result = paymentService.getAdminOrderPayments(1L);

        assertTrue(result.isEmpty());
        verifyNoInteractions(currentUserProvider);
    }

    @Test
    void getAdminOrderPaymentsShouldReturnChronologicalAttemptsIncludingRefundedAt() {
        Order order = buildOrder(1L, 10L, OrderStatus.CANCELLED);
        LocalDateTime refundedAt = LocalDateTime.of(2026, 12, 15, 12, 0);

        Payment refunded = buildPayment(53L, order, PaymentStatus.REFUNDED);
        refunded.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 15));
        refunded.setRefundedAt(refundedAt);

        Payment approved = buildPayment(52L, order, PaymentStatus.APPROVED);
        approved.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 10));

        Payment rejected = buildPayment(51L, order, PaymentStatus.REJECTED);
        rejected.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 5));

        when(orderRepository.existsById(1L)).thenReturn(true);
        when(paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(1L))
                .thenReturn(List.of(refunded, approved, rejected));

        List<PaymentResponseDTO> result = paymentService.getAdminOrderPayments(1L);

        assertEquals(3, result.size());
        assertEquals(53L, result.get(0).id());
        assertEquals(1L, result.get(0).orderId());
        assertEquals(new BigDecimal("55000.00"), result.get(0).amount());
        assertEquals(PaymentStatus.REFUNDED, result.get(0).status());
        assertEquals(LocalDateTime.of(2026, 12, 15, 10, 15), result.get(0).createdAt());
        assertEquals(refundedAt, result.get(0).refundedAt());

        assertEquals(52L, result.get(1).id());
        assertEquals(PaymentStatus.APPROVED, result.get(1).status());
        assertNull(result.get(1).refundedAt());

        assertEquals(51L, result.get(2).id());
        assertEquals(PaymentStatus.REJECTED, result.get(2).status());
        assertNull(result.get(2).refundedAt());
        verifyNoInteractions(currentUserProvider);
    }

    @Test
    void getAdminOrderPaymentsShouldRejectInvalidOrderId() {
        assertThrows(BadRequestException.class, () -> paymentService.getAdminOrderPayments(null));
        assertThrows(BadRequestException.class, () -> paymentService.getAdminOrderPayments(0L));
        assertThrows(BadRequestException.class, () -> paymentService.getAdminOrderPayments(-1L));
        verifyNoInteractions(orderRepository, paymentRepository, currentUserProvider);
    }

    @Test
    void getAdminOrderPaymentsForMissingOrderShouldReturnNotFound() {
        when(orderRepository.existsById(99L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> paymentService.getAdminOrderPayments(99L));
        verifyNoInteractions(paymentRepository, currentUserProvider);
    }

    private Order buildOrder(Long id, Long userId, OrderStatus status) {
        Order order = new Order();
        ReflectionTestUtils.setField(order, "id", id);
        User user = new User();
        ReflectionTestUtils.setField(user, "id", userId);
        order.setUser(user);
        order.setStatus(status);
        order.setSubtotal(new BigDecimal("50000.00"));
        order.setDeliveryFee(new BigDecimal("5000.00"));
        order.setTotal(new BigDecimal("55000.00"));
        order.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 0));
        order.setDeliveryDate(LocalDateTime.of(2026, 12, 20, 15, 0));
        return order;
    }

    private Payment buildPayment(Long id, Order order, PaymentStatus status) {
        Payment payment = new Payment();
        ReflectionTestUtils.setField(payment, "id", id);
        payment.setOrder(order);
        payment.setAmount(order.getTotal());
        payment.setStatus(status);
        payment.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 5));
        return payment;
    }
}
