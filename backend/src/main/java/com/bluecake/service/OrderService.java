package com.bluecake.service;

import com.bluecake.dto.order.CreateOrderRequestDTO;
import com.bluecake.dto.order.OrderItemResponseDTO;
import com.bluecake.dto.order.OrderResponseDTO;
import com.bluecake.dto.order.OrderSummaryResponseDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.Cart;
import com.bluecake.entity.CartItem;
import com.bluecake.entity.Order;
import com.bluecake.entity.OrderItem;
import com.bluecake.entity.Payment;
import com.bluecake.entity.ProductVariant;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.enums.ProductMovementReason;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.PaymentRepository;
import com.bluecake.security.CurrentUserProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderService {

    private static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("9999999999.99");

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final AddressService addressService;
    private final InventoryService inventoryService;
    private final CurrentUserProvider currentUserProvider;

    public OrderService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                        OrderRepository orderRepository, PaymentRepository paymentRepository, AddressService addressService,
                        InventoryService inventoryService, CurrentUserProvider currentUserProvider) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.addressService = addressService;
        this.inventoryService = inventoryService;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public OrderResponseDTO createOrder(CreateOrderRequestDTO request) {
        Long userId = currentUserProvider.getCurrentUserId();
        // Cart writes use the same lock. Check for a pending order only after taking it.
        Cart cart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found"));
        if (orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(userId, OrderStatus.PENDING).isPresent()) {
            throw new ConflictException("A pending order already exists");
        }

        List<CartItem> cartItems = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        if (cartItems.isEmpty()) {
            throw new ConflictException("Cannot create an order from an empty cart");
        }

        Address address = addressService.resolveDeliveryAddress(request.addressId());
        LocalDateTime deliveryDate = request.deliveryDate().truncatedTo(ChronoUnit.SECONDS);
        if (deliveryDate.getYear() > 9999) {
            throw new BadRequestException("Delivery date exceeds the supported range");
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (CartItem item : cartItems) {
            quantities.put(item.getProductVariant().getId(), item.getQuantity());
        }
        inventoryService.validateAvailability(quantities);

        LocalDateTime createdAt = LocalDateTime.now(AddressService.BOGOTA_ZONE);
        addressService.validateDeliveryDateForCreation(deliveryDate, createdAt);

        Order order = new Order();
        order.setUser(cart.getUser());
        order.setStatus(OrderStatus.PENDING);
        order.setCreatedAt(createdAt.truncatedTo(ChronoUnit.SECONDS));
        addressService.applyDeliverySnapshot(order, cart.getUser(), address, deliveryDate);

        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem cartItem : cartItems) {
            OrderItem item = snapshotItem(cartItem);
            order.addItem(item);
            subtotal = subtotal.add(itemSubtotal(item));
        }

        BigDecimal total = subtotal.add(order.getDeliveryFee());
        if (total.compareTo(MAX_ORDER_TOTAL) > 0) {
            throw new ConflictException("Order total exceeds the supported amount");
        }
        order.setSubtotal(subtotal);
        order.setTotal(total);
        return toResponse(orderRepository.saveAndFlush(order));
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryResponseDTO> findAdminOrders(OrderStatus status, LocalDate startDate, LocalDate endDate) {
        validateFilterDate(startDate);
        validateFilterDate(endDate);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BadRequestException("Start date must be on or before end date");
        }

        // orders.created_at is stored in Bogotá local time with second precision.
        LocalDateTime fromDate = startDate == null ? null : startDate.atStartOfDay();
        LocalDateTime throughDate = endDate == null ? null : endDate.atTime(23, 59, 59);
        return orderRepository.findForAdministration(status, fromDate, throughDate).stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponseDTO getAdminOrder(Long id) {
        return orderRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }

    @Transactional
    public OrderResponseDTO updateAdminOrderStatus(Long id, OrderStatus requestedStatus) {
        if (!currentUserProvider.isAdmin()) {
            throw new AccessDeniedException("Access denied: insufficient permissions");
        }

        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        OrderStatus nextStatus = switch (order.getStatus()) {
            case CONFIRMED -> OrderStatus.IN_PREPARATION;
            case IN_PREPARATION -> OrderStatus.READY;
            case READY -> OrderStatus.SHIPPED;
            case SHIPPED -> OrderStatus.DELIVERED;
            default -> null;
        };
        if (nextStatus == null || nextStatus != requestedStatus) {
            throw new ConflictException("The requested order status transition is not allowed");
        }

        LocalDateTime now = LocalDateTime.now(AddressService.BOGOTA_ZONE).truncatedTo(ChronoUnit.SECONDS);
        switch (nextStatus) {
            case READY -> inventoryService.recordFinishedProducts(order, ProductMovementReason.PRODUCTION_COMPLETED, now);
            case SHIPPED -> inventoryService.recordFinishedProducts(order, ProductMovementReason.ORDER_SHIPMENT, now);
            case DELIVERED -> order.setDeliveredAt(now);
            default -> { }
        }
        order.setStatus(nextStatus);
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryResponseDTO> findMyOrders() {
        Long userId = currentUserProvider.getCurrentUserId();
        return orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponseDTO getMyOrder(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        currentUserProvider.assertOwner(order.getUser().getId());
        return toResponse(order);
    }

    @Transactional
    public OrderResponseDTO cancelOrder(Long id) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        currentUserProvider.assertOwnerOrAdmin(order.getUser().getId());

        OrderStatus status = order.getStatus();
        if (status != OrderStatus.PENDING && status != OrderStatus.CONFIRMED) {
            throw new ConflictException("Only pending or confirmed orders can be cancelled");
        }

        LocalDateTime cancelledAt = LocalDateTime.now(AddressService.BOGOTA_ZONE).truncatedTo(ChronoUnit.SECONDS);
        if (status == OrderStatus.CONFIRMED) {
            Payment payment = findPaymentToRefund(order);
            inventoryService.restoreForCancelledOrder(order, cancelledAt);
            payment.setStatus(PaymentStatus.REFUNDED);
            payment.setRefundedAt(cancelledAt);
        }

        // PENDING orders reserved no stock. Changing their status releases the cart.
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(cancelledAt);
        return toResponse(order);
    }

    private Payment findPaymentToRefund(Order order) {
        List<Payment> approvedPayments = paymentRepository.findByOrderIdAndStatus(order.getId(), PaymentStatus.APPROVED);
        if (approvedPayments.size() != 1) {
            throw new ConflictException("Confirmed order must have exactly one approved payment");
        }

        Payment payment = approvedPayments.getFirst();
        if (payment.getRefundedAt() != null || order.getTotal().compareTo(payment.getAmount()) != 0) {
            throw new ConflictException("Approved payment does not match the order total or was already refunded");
        }
        return payment;
    }

    /**
     * Confirms a pending order after an approved payment: validates the 48-hour delivery
     * window, deducts the current recipe consumption atomically, empties the client's cart
     * and marks the order as CONFIRMED. It must run inside the payment transaction.
     */
    @Transactional
    public void confirmPurchase(Order order, LocalDateTime now) {
        if (order == null || now == null) {
            throw new BadRequestException("Order and confirmation date are required");
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new ConflictException("Order is not pending");
        }

        addressService.validateDeliveryDateForConfirmation(order.getDeliveryDate(), now);

        List<OrderItem> orderItems = order.getItems();
        if (orderItems.isEmpty()) {
            throw new ConflictException("Order has no items");
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItem item : orderItems) {
            ProductVariant variant = item.getProductVariant();
            if (variant == null || variant.getId() == null || item.getQuantity() == null
                    || item.getQuantity() <= 0) {
                throw new ConflictException("Order item is not valid");
            }
            quantities.merge(variant.getId(), item.getQuantity(), Integer::sum);
        }

        inventoryService.deductForOrder(order, quantities, now);
        clearCartForConfirmation(order.getUser().getId());

        order.setStatus(OrderStatus.CONFIRMED);
        order.setConfirmedAt(now);
        orderRepository.saveAndFlush(order);
    }

    private void clearCartForConfirmation(Long userId) {
        cartRepository.findByUserIdForUpdate(userId).ifPresent(cart -> {
            List<CartItem> items = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
            if (!items.isEmpty()) {
                for (CartItem item : items) {
                    cart.removeItem(item);
                }
                cartItemRepository.deleteAll(items);
                cartItemRepository.flush();
            }
        });
    }

    private OrderSummaryResponseDTO toSummary(Order order) {
        return new OrderSummaryResponseDTO(order.getId(), order.getUser().getId(), order.getStatus(),
                order.getTotal(), order.getCreatedAt(), order.getDeliveryDate());
    }

    private void validateFilterDate(LocalDate date) {
        if (date != null && (date.getYear() < 1000 || date.getYear() > 9999)) {
            throw new BadRequestException("Filter date exceeds the supported range");
        }
    }

    private OrderItem snapshotItem(CartItem cartItem) {
        ProductVariant variant = cartItem.getProductVariant();
        OrderItem item = new OrderItem();
        item.setProductVariant(variant);
        item.setProductName(variant.getProduct().getName());
        item.setSize(variant.getSize());
        item.setFlavor(variant.getFlavor());
        item.setQuantity(cartItem.getQuantity());
        item.setUnitPrice(variant.getPrice());
        return item;
    }

    private BigDecimal itemSubtotal(OrderItem item) {
        return item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
    }

    private OrderResponseDTO toResponse(Order order) {
        List<OrderItemResponseDTO> items = order.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getId))
                .map(item -> new OrderItemResponseDTO(
                        item.getId(), item.getProductVariant().getId(), item.getProductName(),
                        item.getSize(), item.getFlavor(), item.getQuantity(), item.getUnitPrice(), itemSubtotal(item)))
                .toList();
        return new OrderResponseDTO(order.getId(), order.getUser().getId(), order.getStatus(), items,
                order.getSubtotal(), order.getDeliveryFee(), order.getTotal(), addressService.toDeliveryResponse(order),
                order.getCreatedAt(), order.getConfirmedAt(), order.getDeliveredAt(), order.getCancelledAt());
    }
}
