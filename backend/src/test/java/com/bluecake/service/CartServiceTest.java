package com.bluecake.service;

import com.bluecake.dto.cart.AddCartItemRequestDTO;
import com.bluecake.dto.cart.CartResponseDTO;
import com.bluecake.dto.cart.UpdateCartItemRequestDTO;
import com.bluecake.entity.Cart;
import com.bluecake.entity.CartItem;
import com.bluecake.entity.Order;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.security.CurrentUserProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock private CartRepository cartRepository;
    @Mock private CartItemRepository cartItemRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private ProductVariantRepository productVariantRepository;
    @Mock private InventoryService inventoryService;
    @Mock private CurrentUserProvider currentUserProvider;

    private CartService cartService;
    private User client;
    private Cart cart;
    private Product product;
    private ProductVariant variant1;
    private ProductVariant variant2;

    @BeforeEach
    void setUp() {
        cartService = new CartService(
                cartRepository,
                cartItemRepository,
                orderRepository,
                productVariantRepository,
                inventoryService,
                currentUserProvider);

        client = new User();
        ReflectionTestUtils.setField(client, "id", 10L);
        client.setEmail("laura@example.com");
        client.setRole(Role.CLIENT);

        cart = new Cart();
        ReflectionTestUtils.setField(cart, "id", 100L);
        cart.setUser(client);

        product = new Product();
        ReflectionTestUtils.setField(product, "id", 20L);
        product.setName("Torta de Chocolate");
        product.setImageUrl("https://example.com/torta.jpg");
        product.setActive(true);

        variant1 = variant(101L, product, "Mediana", "Chocolate", new BigDecimal("55000.5"));
        variant2 = variant(102L, product, "Grande", "Vainilla", new BigDecimal("72000.25"));
    }

    @Test
    void shouldAddNewItemToEmptyCartAndCalculateSubtotals() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(101L)).thenReturn(Optional.of(variant1));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        when(cartItemRepository.saveAndFlush(any(CartItem.class))).thenAnswer(inv -> {
            CartItem item = inv.getArgument(0);
            ReflectionTestUtils.setField(item, "id", 500L);
            return item;
        });

        CartResponseDTO response = cartService.addItem(new AddCartItemRequestDTO(101L, 2));

        verify(inventoryService).validateAvailability(Map.of(101L, 2));
        ArgumentCaptor<CartItem> captor = ArgumentCaptor.forClass(CartItem.class);
        verify(cartItemRepository).saveAndFlush(captor.capture());
        assertSame(cart, captor.getValue().getCart());
        assertSame(variant1, captor.getValue().getProductVariant());
        assertEquals(2, captor.getValue().getQuantity());

        assertEquals(100L, response.id());
        assertEquals(1, response.items().size());
        assertEquals(500L, response.items().get(0).id());
        assertEquals(101L, response.items().get(0).variantId());
        assertEquals("Torta de Chocolate", response.items().get(0).productName());
        assertEquals("https://example.com/torta.jpg", response.items().get(0).imageUrl());
        assertEquals("Mediana", response.items().get(0).size());
        assertEquals("Chocolate", response.items().get(0).flavor());
        assertEquals(2, response.items().get(0).quantity());
        assertEquals(new BigDecimal("55000.50"), response.items().get(0).unitPrice());
        assertEquals(new BigDecimal("110001.00"), response.items().get(0).subtotal());
        assertEquals(new BigDecimal("110001.00"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertTrue(response.available());
    }

    @Test
    void shouldIncrementExistingItemAndAccumulateProjectedQuantitiesWithOtherItems() {
        CartItem existing1 = cartItem(50L, cart, variant1, 2);
        CartItem existing2 = cartItem(51L, cart, variant2, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(101L)).thenReturn(Optional.of(variant1));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(existing1, existing2));
        when(cartItemRepository.saveAndFlush(existing1)).thenReturn(existing1);

        CartResponseDTO response = cartService.addItem(new AddCartItemRequestDTO(101L, 3));

        verify(inventoryService).validateAvailability(Map.of(101L, 5, 102L, 1));
        verify(cartItemRepository).saveAndFlush(existing1);
        assertEquals(5, existing1.getQuantity());

        assertEquals(2, response.items().size());
        assertEquals(50L, response.items().get(0).id());
        assertEquals(5, response.items().get(0).quantity());
        assertEquals(new BigDecimal("275002.50"), response.items().get(0).subtotal());
        assertEquals(51L, response.items().get(1).id());
        assertEquals(1, response.items().get(1).quantity());
        assertEquals(new BigDecimal("72000.25"), response.items().get(1).subtotal());
        assertEquals(new BigDecimal("347002.75"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertTrue(response.available());
    }

    @Test
    void shouldRejectIntegerOverflowWhenSummingExistingQuantity() {
        CartItem existing = cartItem(50L, cart, variant1, Integer.MAX_VALUE);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(101L)).thenReturn(Optional.of(variant1));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(existing));

        assertThrows(BadRequestException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(101L, 1)));

        verifyNoInteractions(inventoryService);
        verify(cartItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectInvalidInputsBeforeTouchingRepositories() {
        assertThrows(BadRequestException.class, () -> cartService.addItem(null));
        assertThrows(BadRequestException.class, () -> cartService.addItem(new AddCartItemRequestDTO(null, 1)));
        assertThrows(BadRequestException.class, () -> cartService.addItem(new AddCartItemRequestDTO(0L, 1)));
        assertThrows(BadRequestException.class, () -> cartService.addItem(new AddCartItemRequestDTO(-5L, 1)));
        assertThrows(BadRequestException.class, () -> cartService.addItem(new AddCartItemRequestDTO(101L, null)));
        assertThrows(BadRequestException.class, () -> cartService.addItem(new AddCartItemRequestDTO(101L, 0)));
        assertThrows(BadRequestException.class, () -> cartService.addItem(new AddCartItemRequestDTO(101L, -2)));

        verifyNoInteractions(
                currentUserProvider,
                cartRepository,
                cartItemRepository,
                orderRepository,
                productVariantRepository,
                inventoryService);
    }

    @Test
    void shouldThrowNotFoundWhenCartDoesNotExist() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(101L, 1)));

        assertEquals("Cart not found", ex.getMessage());
        verifyNoInteractions(orderRepository, productVariantRepository, cartItemRepository, inventoryService);
    }

    @Test
    void shouldThrowNotFoundWhenVariantDoesNotExist() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(999L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(999L, 1)));

        assertEquals("Variant not found", ex.getMessage());
        verifyNoInteractions(cartItemRepository, inventoryService);
    }

    @Test
    void shouldThrowConflictWhenPendingOrderLocksCart() {
        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 77L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(101L, 1)));

        assertEquals("Cart cannot be modified while a pending order exists", ex.getMessage());
        verifyNoInteractions(productVariantRepository, cartItemRepository, inventoryService);
    }

    @Test
    void shouldThrowConflictAndNotPersistWhenAvailabilityValidationFails() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(101L)).thenReturn(Optional.of(variant1));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        doThrow(new ConflictException("Insufficient ingredient stock for the requested quantities"))
                .when(inventoryService).validateAvailability(Map.of(101L, 4));

        assertThrows(ConflictException.class,
                () -> cartService.addItem(new AddCartItemRequestDTO(101L, 4)));

        verify(cartItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldBuildEmptyCartResponseWithZeroSubtotal() {
        CartResponseDTO response = cartService.buildCartResponse(cart, List.of(), null, false);

        assertEquals(100L, response.id());
        assertTrue(response.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertFalse(response.available());
    }

    @Test
    void shouldReturnEmptyCartWithZeroSubtotalAndAvailableFalse() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());

        CartResponseDTO response = cartService.getCart();

        assertEquals(100L, response.id());
        assertTrue(response.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertFalse(response.available());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void shouldReturnPopulatedCartWithCurrentPricesAndAvailableTrue() {
        CartItem item1 = cartItem(50L, cart, variant1, 2);
        CartItem item2 = cartItem(51L, cart, variant2, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item1, item2));

        CartResponseDTO response = cartService.getCart();

        verify(inventoryService).validateAvailability(Map.of(101L, 2, 102L, 1));
        assertEquals(100L, response.id());
        assertEquals(2, response.items().size());
        assertEquals(new BigDecimal("55000.50"), response.items().get(0).unitPrice());
        assertEquals(new BigDecimal("110001.00"), response.items().get(0).subtotal());
        assertEquals(new BigDecimal("72000.25"), response.items().get(1).unitPrice());
        assertEquals(new BigDecimal("72000.25"), response.items().get(1).subtotal());
        assertEquals(new BigDecimal("182001.25"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertTrue(response.available());
    }

    @Test
    void shouldReturnLockedCartWithOrthogonalAvailabilityWhenPendingOrderExists() {
        CartItem item = cartItem(50L, cart, variant1, 2);
        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 77L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item));

        CartResponseDTO availableResponse = cartService.getCart();
        assertTrue(availableResponse.locked());
        assertEquals(77L, availableResponse.pendingOrderId());
        assertTrue(availableResponse.available());

        doThrow(new ConflictException("Insufficient ingredient stock for the requested quantities"))
                .when(inventoryService).validateAvailability(Map.of(101L, 2));

        CartResponseDTO unavailableResponse = cartService.getCart();
        assertTrue(unavailableResponse.locked());
        assertEquals(77L, unavailableResponse.pendingOrderId());
        assertFalse(unavailableResponse.available());
    }

    @Test
    void shouldThrowNotFoundOnGetCartWhenCartMissing() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> cartService.getCart());
        assertEquals("Cart not found", ex.getMessage());
        verifyNoInteractions(orderRepository, cartItemRepository, inventoryService);
    }

    @Test
    void shouldUpdateItemQuantityAndValidateProjectedCartQuantities() {
        CartItem item1 = cartItem(50L, cart, variant1, 2);
        CartItem item2 = cartItem(51L, cart, variant2, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item1, item2));
        when(cartItemRepository.saveAndFlush(item1)).thenReturn(item1);

        CartResponseDTO response = cartService.updateItem(50L, new UpdateCartItemRequestDTO(4));

        verify(inventoryService).validateAvailability(Map.of(101L, 4, 102L, 1));
        verify(cartItemRepository).saveAndFlush(item1);
        assertEquals(4, item1.getQuantity());
        assertEquals(new BigDecimal("220002.00"), response.items().get(0).subtotal());
        assertEquals(new BigDecimal("292002.25"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertTrue(response.available());
    }

    @Test
    void shouldRejectInvalidUpdateInputsBeforeTouchingRepositories() {
        assertThrows(BadRequestException.class, () -> cartService.updateItem(null, new UpdateCartItemRequestDTO(1)));
        assertThrows(BadRequestException.class, () -> cartService.updateItem(0L, new UpdateCartItemRequestDTO(1)));
        assertThrows(BadRequestException.class, () -> cartService.updateItem(-5L, new UpdateCartItemRequestDTO(1)));
        assertThrows(BadRequestException.class, () -> cartService.updateItem(50L, null));
        assertThrows(BadRequestException.class, () -> cartService.updateItem(50L, new UpdateCartItemRequestDTO(null)));
        assertThrows(BadRequestException.class, () -> cartService.updateItem(50L, new UpdateCartItemRequestDTO(0)));
        assertThrows(BadRequestException.class, () -> cartService.updateItem(50L, new UpdateCartItemRequestDTO(-3)));

        verifyNoInteractions(
                currentUserProvider,
                cartRepository,
                cartItemRepository,
                orderRepository,
                productVariantRepository,
                inventoryService);
    }

    @Test
    void shouldRejectUpdateItemWhenLockedByPendingOrder() {
        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 77L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> cartService.updateItem(50L, new UpdateCartItemRequestDTO(2)));

        assertEquals("Cart cannot be modified while a pending order exists", ex.getMessage());
        verifyNoInteractions(cartItemRepository, inventoryService);
    }

    @Test
    void shouldReturn403WhenUpdatingAnotherClientsCartItemAnd404WhenMissing() {
        Cart otherCart = new Cart();
        ReflectionTestUtils.setField(otherCart, "id", 200L);
        CartItem otherItem = cartItem(99L, otherCart, variant1, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        when(cartItemRepository.findById(99L)).thenReturn(Optional.of(otherItem));
        when(cartItemRepository.findById(888L)).thenReturn(Optional.empty());

        AccessDeniedException forbidden = assertThrows(AccessDeniedException.class,
                () -> cartService.updateItem(99L, new UpdateCartItemRequestDTO(2)));
        assertEquals("Access denied: insufficient permissions", forbidden.getMessage());

        ResourceNotFoundException notFound = assertThrows(ResourceNotFoundException.class,
                () -> cartService.updateItem(888L, new UpdateCartItemRequestDTO(2)));
        assertEquals("Cart item not found", notFound.getMessage());

        verifyNoInteractions(inventoryService);
        verify(cartItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldNotPersistUpdateWhenAvailabilityValidationFails() {
        CartItem item = cartItem(50L, cart, variant1, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item));
        doThrow(new ConflictException("Insufficient ingredient stock for the requested quantities"))
                .when(inventoryService).validateAvailability(Map.of(101L, 10));

        assertThrows(ConflictException.class,
                () -> cartService.updateItem(50L, new UpdateCartItemRequestDTO(10)));

        assertEquals(1, item.getQuantity());
        verify(cartItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldDeleteItemWhenRemainingItemIsUnavailableAndReturnAvailableFalse() {
        CartItem item1 = cartItem(50L, cart, variant1, 2);
        CartItem item2 = cartItem(51L, cart, variant2, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item1, item2));
        doThrow(new ConflictException("Variant is not available: 102"))
                .when(inventoryService).validateAvailability(Map.of(102L, 1));

        CartResponseDTO response = cartService.deleteItem(50L);

        verify(cartItemRepository).delete(item1);
        verify(cartItemRepository).flush();
        verify(inventoryService).validateAvailability(Map.of(102L, 1));
        assertNull(item1.getCart());
        assertEquals(1, response.items().size());
        assertEquals(51L, response.items().get(0).id());
        assertEquals(new BigDecimal("72000.25"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertFalse(response.available());
    }

    @Test
    void shouldDeleteItemLeavingAvailableTrueAndDeleteLastItemLeavingEmptyCart() {
        CartItem item1 = cartItem(50L, cart, variant1, 2);
        CartItem item2 = cartItem(51L, cart, variant2, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item1, item2));

        CartResponseDTO afterFirstDelete = cartService.deleteItem(50L);
        assertEquals(1, afterFirstDelete.items().size());
        assertEquals(51L, afterFirstDelete.items().get(0).id());
        assertEquals(new BigDecimal("72000.25"), afterFirstDelete.subtotal());
        assertTrue(afterFirstDelete.available());

        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item2));
        CartResponseDTO afterLastDelete = cartService.deleteItem(51L);
        assertTrue(afterLastDelete.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), afterLastDelete.subtotal());
        assertFalse(afterLastDelete.locked());
        assertNull(afterLastDelete.pendingOrderId());
        assertFalse(afterLastDelete.available());
        verify(inventoryService, times(1)).validateAvailability(any());
    }

    @Test
    void shouldRejectInvalidDeleteInputsLockAndOwnershipViolations() {
        assertThrows(BadRequestException.class, () -> cartService.deleteItem(null));
        assertThrows(BadRequestException.class, () -> cartService.deleteItem(0L));
        assertThrows(BadRequestException.class, () -> cartService.deleteItem(-1L));
        verifyNoInteractions(currentUserProvider, cartRepository, cartItemRepository, orderRepository, inventoryService);

        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 77L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        assertThrows(ConflictException.class, () -> cartService.deleteItem(50L));

        Cart otherCart = new Cart();
        ReflectionTestUtils.setField(otherCart, "id", 200L);
        CartItem otherItem = cartItem(99L, otherCart, variant1, 1);

        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        when(cartItemRepository.findById(99L)).thenReturn(Optional.of(otherItem));
        when(cartItemRepository.findById(888L)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> cartService.deleteItem(99L));
        assertThrows(ResourceNotFoundException.class, () -> cartService.deleteItem(888L));
        verify(cartItemRepository, never()).delete(any());
    }

    @Test
    void shouldClearPopulatedCartIncludingUnavailableItemsWithoutTouchingInventoryOrDeletingCart() {
        variant2.setActive(false);
        CartItem item1 = cartItem(50L, cart, variant1, 2);
        CartItem item2 = cartItem(51L, cart, variant2, 1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(item1, item2));

        CartResponseDTO response = cartService.clearCart();

        verify(cartItemRepository).deleteAll(List.of(item1, item2));
        verify(cartItemRepository).flush();
        verify(cartRepository, never()).delete(any());
        verifyNoInteractions(inventoryService);
        assertNull(item1.getCart());
        assertNull(item2.getCart());
        assertTrue(cart.getItems().isEmpty());

        assertEquals(100L, response.id());
        assertTrue(response.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertFalse(response.available());
    }

    @Test
    void shouldClearAlreadyEmptyCartCleanlyWithoutUnnecessaryWrites() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());

        CartResponseDTO response = cartService.clearCart();

        verify(cartItemRepository, never()).deleteAll(any());
        verify(cartItemRepository, never()).flush();
        verify(cartRepository, never()).delete(any());
        verifyNoInteractions(inventoryService);

        assertEquals(100L, response.id());
        assertTrue(response.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), response.subtotal());
        assertFalse(response.locked());
        assertNull(response.pendingOrderId());
        assertFalse(response.available());
    }

    @Test
    void shouldRejectClearCartWhenPendingOrderLocksCartOrCartMissing() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.empty());

        ResourceNotFoundException notFound = assertThrows(ResourceNotFoundException.class, () -> cartService.clearCart());
        assertEquals("Cart not found", notFound.getMessage());
        verifyNoInteractions(orderRepository, cartItemRepository, inventoryService);

        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 77L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        ConflictException conflict = assertThrows(ConflictException.class, () -> cartService.clearCart());
        assertEquals("Cart cannot be modified while a pending order exists", conflict.getMessage());
        verifyNoInteractions(cartItemRepository, inventoryService);
    }

    private ProductVariant variant(Long id, Product product, String size, String flavor, BigDecimal price) {
        ProductVariant variant = new ProductVariant();
        ReflectionTestUtils.setField(variant, "id", id);
        ReflectionTestUtils.setField(variant, "product", product);
        variant.setSize(size);
        variant.setFlavor(flavor);
        variant.setPrice(price);
        variant.setActive(true);
        return variant;
    }

    private CartItem cartItem(Long id, Cart cart, ProductVariant variant, int quantity) {
        CartItem item = new CartItem();
        ReflectionTestUtils.setField(item, "id", id);
        item.setProductVariant(variant);
        item.setQuantity(quantity);
        cart.addItem(item);
        return item;
    }
}
