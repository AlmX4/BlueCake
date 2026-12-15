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
import com.bluecake.entity.ProductVariant;
import com.bluecake.enums.OrderStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.security.CurrentUserProvider;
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
    private final AddressService addressService;
    private final InventoryService inventoryService;
    private final CurrentUserProvider currentUserProvider;

    public OrderService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                        OrderRepository orderRepository, AddressService addressService,
                        InventoryService inventoryService, CurrentUserProvider currentUserProvider) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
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
