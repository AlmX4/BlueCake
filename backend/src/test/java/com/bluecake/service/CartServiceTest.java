package com.bluecake.service;

import com.bluecake.dto.cart.AddCartItemRequestDTO;
import com.bluecake.dto.cart.CartResponseDTO;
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
