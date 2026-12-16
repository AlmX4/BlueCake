package com.bluecake.service;

import com.bluecake.dto.payment.PaymentRequestDTO;
import com.bluecake.dto.payment.PaymentResponseDTO;
import com.bluecake.dto.payment.PaymentResultResponseDTO;
import com.bluecake.entity.Order;
import com.bluecake.entity.Payment;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.PaymentRepository;
import com.bluecake.security.CurrentUserProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Business service for simulated payments and payment attempts.
 */
@Service
public class PaymentService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final AddressService addressService;
    private final CurrentUserProvider currentUserProvider;
    private final OrderService orderService;

    public PaymentService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            AddressService addressService,
            CurrentUserProvider currentUserProvider,
            OrderService orderService) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.addressService = addressService;
        this.currentUserProvider = currentUserProvider;
        this.orderService = orderService;
    }

    /**
     * Registers a simulated payment attempt. Rejections keep the order PENDING; approvals
     * confirm the order, consume ingredient stock and clear the cart in the same transaction.
     */
    @Transactional
    public PaymentResultResponseDTO simulatePayment(Long orderId, PaymentRequestDTO request) {
        if (orderId == null || orderId <= 0) {
            throw new BadRequestException("Order id must be positive");
        }
        if (request == null || request.approved() == null) {
            throw new BadRequestException("Approved flag is required");
        }

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        currentUserProvider.assertOwner(order.getUser().getId());

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new ConflictException("Order is not pending");
        }

        LocalDateTime now = LocalDateTime.now(AddressService.BOGOTA_ZONE)
                .truncatedTo(ChronoUnit.SECONDS);
        addressService.validateDeliveryDateForConfirmation(order.getDeliveryDate(), now);

        if (!request.approved()) {
            Payment rejected = createPayment(order, PaymentStatus.REJECTED, now);
            Payment saved = paymentRepository.saveAndFlush(rejected);
            return new PaymentResultResponseDTO(toResponse(saved), order.getStatus());
        }

        if (paymentRepository.existsByOrderIdAndStatus(orderId, PaymentStatus.APPROVED)) {
            throw new ConflictException("Order already has an approved payment");
        }

        orderService.confirmPurchase(order, now);
        Payment approved = createPayment(order, PaymentStatus.APPROVED, now);
        Payment saved = paymentRepository.saveAndFlush(approved);
        return new PaymentResultResponseDTO(toResponse(saved), order.getStatus());
    }

    /**
     * Returns the payment attempts of an order owned by the authenticated client.
     */
    @Transactional(readOnly = true)
    public List<PaymentResponseDTO> getOrderPayments(Long orderId) {
        if (orderId == null || orderId <= 0) {
            throw new BadRequestException("Order id must be positive");
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        currentUserProvider.assertOwner(order.getUser().getId());

        return paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderId).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Returns the payment attempts of any existing order for administrative review.
     */
    @Transactional(readOnly = true)
    public List<PaymentResponseDTO> getAdminOrderPayments(Long orderId) {
        if (orderId == null || orderId <= 0) {
            throw new BadRequestException("Order id must be positive");
        }
        if (!orderRepository.existsById(orderId)) {
            throw new ResourceNotFoundException("Order not found");
        }

        return paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderId).stream()
                .map(this::toResponse)
                .toList();
    }

    private Payment createPayment(Order order, PaymentStatus status, LocalDateTime now) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotal());
        payment.setStatus(status);
        payment.setCreatedAt(now);
        return payment;
    }

    private PaymentResponseDTO toResponse(Payment payment) {
        return new PaymentResponseDTO(
                payment.getId(),
                payment.getOrder().getId(),
                payment.getAmount(),
                payment.getStatus(),
                payment.getCreatedAt(),
                payment.getRefundedAt());
    }
}
