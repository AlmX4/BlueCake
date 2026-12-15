package com.bluecake.service;

import com.bluecake.dto.order.DeliveryResponseDTO;
import com.bluecake.dto.order.OrderResponseDTO;
import com.bluecake.dto.order.OrderSummaryResponseDTO;
import com.bluecake.entity.Cart;
import com.bluecake.entity.CartItem;
import com.bluecake.entity.Order;
import com.bluecake.entity.OrderItem;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.security.CurrentUserProvider;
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
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private CartRepository cartRepository;

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private AddressService addressService;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private OrderService orderService;

    @Test
    void findMyOrdersShouldUseCurrentUserAndMapSummaries() {
        Order newer = buildOrder(6L, 10L, OrderStatus.PENDING, "55000.00");
        Order older = buildOrder(5L, 10L, OrderStatus.DELIVERED, "70000.00");
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(10L))
                .thenReturn(List.of(newer, older));

        List<OrderSummaryResponseDTO> result = orderService.findMyOrders();

        assertEquals(2, result.size());
        assertEquals(6L, result.get(0).id());
        assertEquals(10L, result.get(0).userId());
        assertEquals(OrderStatus.PENDING, result.get(0).status());
        assertEquals(new BigDecimal("55000.00"), result.get(0).total());
        assertEquals(5L, result.get(1).id());
        verify(orderRepository).findByUserIdOrderByCreatedAtDescIdDesc(10L);
    }

    @Test
    void findMyOrdersShouldReturnEmptyListWhenClientHasNoOrders() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(10L)).thenReturn(List.of());

        assertEquals(0, orderService.findMyOrders().size());
    }

    @Test
    void getMyOrderShouldReturnOwnOrderWithHistoricalDetail() {
        Order order = buildOrder(5L, 10L, OrderStatus.PENDING, "55000.00");
        ProductVariant variant = buildVariant(101L);
        OrderItem item = buildItem(1L, variant, "Torta", "Mediana", "Chocolate", 2, "25000.00");
        order.addItem(item);
        DeliveryResponseDTO delivery = new DeliveryResponseDTO(
                "Laura Torres", "3001234567", "Calle 1 # 2-3", "Centro", "Cúcuta", "Torre A",
                LocalDateTime.of(2026, 12, 20, 15, 0));
        when(orderRepository.findById(5L)).thenReturn(Optional.of(order));
        when(addressService.toDeliveryResponse(order)).thenReturn(delivery);

        OrderResponseDTO result = orderService.getMyOrder(5L);

        assertEquals(5L, result.id());
        assertEquals(10L, result.userId());
        assertEquals(OrderStatus.PENDING, result.status());
        assertEquals(1, result.items().size());
        assertEquals("Torta", result.items().get(0).productName());
        assertEquals(2, result.items().get(0).quantity());
        assertEquals(new BigDecimal("50000.00"), result.items().get(0).subtotal());
        assertEquals("Laura Torres", result.delivery().recipientName());
        verify(currentUserProvider).assertOwner(10L);
    }

    @Test
    void getMyOrderShouldRejectAnotherClientsOrder() {
        Order order = buildOrder(5L, 20L, OrderStatus.PENDING, "55000.00");
        when(orderRepository.findById(5L)).thenReturn(Optional.of(order));
        doThrow(new AccessDeniedException("Access denied: insufficient permissions"))
                .when(currentUserProvider).assertOwner(20L);

        assertThrows(AccessDeniedException.class, () -> orderService.getMyOrder(5L));
    }

    @Test
    void getMyOrderShouldThrowNotFoundWhenOrderDoesNotExist() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> orderService.getMyOrder(99L));
    }

    @Test
    void confirmPurchaseShouldDeductStockClearCartAndConfirmOrder() {
        Order order = buildOrder(5L, 10L, OrderStatus.PENDING, "55000.00");
        order.addItem(buildItem(1L, buildVariant(101L), "Torta", "Mediana", "Chocolate",
                2, "25000.00"));
        Cart cart = buildCart(77L, 10L);
        CartItem cartItem = buildCartItem(buildVariant(101L), 2);
        cart.addItem(cartItem);
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 12, 0);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(cartItemRepository.findByCartIdOrderByIdAsc(77L)).thenReturn(List.of(cartItem));

        orderService.confirmPurchase(order, now);

        verify(inventoryService).deductForOrder(eq(order), eq(Map.of(101L, 2)), eq(now));
        verify(cartItemRepository).deleteAll(List.of(cartItem));
        verify(cartItemRepository).flush();
        verify(addressService).validateDeliveryDateForConfirmation(order.getDeliveryDate(), now);
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals(now, order.getConfirmedAt());
        assertTrue(cart.getItems().isEmpty());
        verify(orderRepository).saveAndFlush(order);
    }

    @Test
    void confirmPurchaseShouldNotChangeOrderOrCartWhenInventoryRejects() {
        Order order = buildOrder(5L, 10L, OrderStatus.PENDING, "55000.00");
        order.addItem(buildItem(1L, buildVariant(101L), "Torta", "Mediana", "Chocolate",
                2, "25000.00"));
        Cart cart = buildCart(77L, 10L);
        CartItem cartItem = buildCartItem(buildVariant(101L), 2);
        cart.addItem(cartItem);
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 12, 0);
        doThrow(new ConflictException("Insufficient ingredient stock for the requested quantities"))
                .when(inventoryService).deductForOrder(eq(order), any(), eq(now));

        assertThrows(ConflictException.class, () -> orderService.confirmPurchase(order, now));

        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(List.of(cartItem), cart.getItems());
        verify(cartItemRepository, never()).deleteAll(any());
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void confirmPurchaseShouldRejectOrderThatIsNotPending() {
        Order order = buildOrder(5L, 10L, OrderStatus.CONFIRMED, "55000.00");

        assertThrows(ConflictException.class,
                () -> orderService.confirmPurchase(order, LocalDateTime.of(2026, 12, 15, 12, 0)));
        verifyNoInteractions(inventoryService);
    }

    private Cart buildCart(Long id, Long userId) {
        Cart cart = new Cart();
        ReflectionTestUtils.setField(cart, "id", id);
        cart.setUser(buildUser(userId));
        return cart;
    }

    private CartItem buildCartItem(ProductVariant variant, Integer quantity) {
        CartItem item = new CartItem();
        item.setProductVariant(variant);
        item.setQuantity(quantity);
        return item;
    }

    private Order buildOrder(Long id, Long userId, OrderStatus status, String total) {
        Order order = new Order();
        ReflectionTestUtils.setField(order, "id", id);
        order.setUser(buildUser(userId));
        order.setStatus(status);
        order.setSubtotal(new BigDecimal(total).subtract(new BigDecimal("5000.00")));
        order.setDeliveryFee(new BigDecimal("5000.00"));
        order.setTotal(new BigDecimal(total));
        order.setCreatedAt(LocalDateTime.of(2026, 12, 15, 10, 0));
        order.setDeliveryDate(LocalDateTime.of(2026, 12, 20, 15, 0));
        return order;
    }

    private User buildUser(Long id) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private ProductVariant buildVariant(Long id) {
        ProductVariant variant = new ProductVariant();
        ReflectionTestUtils.setField(variant, "id", id);
        return variant;
    }

    private OrderItem buildItem(Long id, ProductVariant variant, String productName, String size,
                                String flavor, Integer quantity, String unitPrice) {
        OrderItem item = new OrderItem();
        ReflectionTestUtils.setField(item, "id", id);
        item.setProductVariant(variant);
        item.setProductName(productName);
        item.setSize(size);
        item.setFlavor(flavor);
        item.setQuantity(quantity);
        item.setUnitPrice(new BigDecimal(unitPrice));
        return item;
    }
}
