package com.bluecake.service;

import com.bluecake.dto.cart.AddCartItemRequestDTO;
import com.bluecake.dto.cart.CartItemResponseDTO;
import com.bluecake.dto.cart.CartResponseDTO;
import com.bluecake.dto.cart.UpdateCartItemRequestDTO;
import com.bluecake.entity.Cart;
import com.bluecake.entity.CartItem;
import com.bluecake.entity.Order;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.enums.OrderStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.security.CurrentUserProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Business service for the authenticated client's shopping cart.
 */
@Service
public class CartService {

    private static final int MONEY_SCALE = 2;
    private static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(MONEY_SCALE, MONEY_ROUNDING);
    private static final String ACCESS_DENIED_MESSAGE = "Access denied: insufficient permissions";
    private static final String LOCKED_CART_MESSAGE = "Cart cannot be modified while a pending order exists";

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final ProductVariantRepository productVariantRepository;
    private final InventoryService inventoryService;
    private final CurrentUserProvider currentUserProvider;

    public CartService(
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            OrderRepository orderRepository,
            ProductVariantRepository productVariantRepository,
            InventoryService inventoryService,
            CurrentUserProvider currentUserProvider) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
        this.productVariantRepository = productVariantRepository;
        this.inventoryService = inventoryService;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * Retrieves the authenticated client's cart with current variant prices, calculated subtotals,
     * lock state from any pending order, and accumulated availability without reserving stock.
     */
    @Transactional(readOnly = true)
    public CartResponseDTO getCart() {
        Long userId = currentUserProvider.getCurrentUserId();
        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found"));

        Long pendingOrderId = orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(userId, OrderStatus.PENDING)
                .map(Order::getId)
                .orElse(null);

        List<CartItem> items = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        boolean available = evaluateAvailability(items);

        return buildCartResponse(cart, items, pendingOrderId, available);
    }

    /**
     * Adds a product variant to the authenticated client's cart, incrementing quantity if the
     * variant is already present, and validates accumulated ingredient availability without
     * reserving or deducting stock.
     */
    @Transactional
    public CartResponseDTO addItem(AddCartItemRequestDTO request) {
        validateAddRequest(request);

        Long userId = currentUserProvider.getCurrentUserId();
        Cart cart = lockCartAndEnsureUnlocked(userId);

        ProductVariant variant = productVariantRepository.findById(request.variantId())
                .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));

        List<CartItem> existingItems = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        Map<Long, Integer> projectedQuantities = new LinkedHashMap<>();
        CartItem existingItem = null;

        for (CartItem item : existingItems) {
            Long itemVariantId = item.getProductVariant().getId();
            if (itemVariantId.equals(request.variantId())) {
                existingItem = item;
                long sum = (long) item.getQuantity() + request.quantity();
                if (sum > Integer.MAX_VALUE) {
                    throw new BadRequestException("Quantity exceeds maximum allowed value");
                }
                projectedQuantities.put(itemVariantId, (int) sum);
            } else {
                projectedQuantities.put(itemVariantId, item.getQuantity());
            }
        }

        if (existingItem == null) {
            projectedQuantities.put(request.variantId(), request.quantity());
        }

        inventoryService.validateAvailability(projectedQuantities);

        List<CartItem> updatedItems = new ArrayList<>(existingItems);
        if (existingItem != null) {
            existingItem.setQuantity(projectedQuantities.get(request.variantId()));
            CartItem savedItem = cartItemRepository.saveAndFlush(existingItem);
            int index = updatedItems.indexOf(existingItem);
            if (index >= 0) {
                updatedItems.set(index, savedItem);
            }
        } else {
            CartItem newItem = new CartItem();
            newItem.setProductVariant(variant);
            newItem.setQuantity(request.quantity());
            cart.addItem(newItem);
            CartItem savedItem = cartItemRepository.saveAndFlush(newItem);
            updatedItems.add(savedItem);
        }

        return buildCartResponse(cart, updatedItems, null, true);
    }

    /**
     * Updates the quantity of an item in the authenticated client's cart, validating ownership,
     * lock state, commercial status, and accumulated ingredient availability without reserving stock.
     */
    @Transactional
    public CartResponseDTO updateItem(Long itemId, UpdateCartItemRequestDTO request) {
        validateItemId(itemId);
        validateUpdateRequest(request);

        Long userId = currentUserProvider.getCurrentUserId();
        Cart cart = lockCartAndEnsureUnlocked(userId);

        List<CartItem> existingItems = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        CartItem targetItem = locateOwnedItem(existingItems, itemId);

        Map<Long, Integer> projectedQuantities = new LinkedHashMap<>();
        for (CartItem item : existingItems) {
            Long variantId = item.getProductVariant().getId();
            int projectedQuantity = item.getId().equals(targetItem.getId()) ? request.quantity() : item.getQuantity();
            projectedQuantities.put(variantId, projectedQuantity);
        }

        inventoryService.validateAvailability(projectedQuantities);

        targetItem.setQuantity(request.quantity());
        CartItem savedItem = cartItemRepository.saveAndFlush(targetItem);

        List<CartItem> updatedItems = new ArrayList<>(existingItems);
        int index = updatedItems.indexOf(targetItem);
        if (index >= 0) {
            updatedItems.set(index, savedItem);
        }

        return buildCartResponse(cart, updatedItems, null, true);
    }

    /**
     * Removes an item from the authenticated client's cart without requiring remaining items to be
     * available, then recalculates subtotals and availability for the remaining cart.
     */
    @Transactional
    public CartResponseDTO deleteItem(Long itemId) {
        validateItemId(itemId);

        Long userId = currentUserProvider.getCurrentUserId();
        Cart cart = lockCartAndEnsureUnlocked(userId);

        List<CartItem> existingItems = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        CartItem targetItem = locateOwnedItem(existingItems, itemId);

        cart.removeItem(targetItem);
        cartItemRepository.delete(targetItem);
        cartItemRepository.flush();

        List<CartItem> remainingItems = new ArrayList<>(Math.max(0, existingItems.size() - 1));
        for (CartItem item : existingItems) {
            if (!item.getId().equals(targetItem.getId())) {
                remainingItems.add(item);
            }
        }

        boolean available = evaluateAvailability(remainingItems);
        return buildCartResponse(cart, remainingItems, null, available);
    }

    /**
     * Removes all items from the authenticated client's cart while preserving the cart entity,
     * without requiring items to be available and without affecting ingredient stock.
     */
    @Transactional
    public CartResponseDTO clearCart() {
        Long userId = currentUserProvider.getCurrentUserId();
        Cart cart = lockCartAndEnsureUnlocked(userId);

        List<CartItem> existingItems = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        if (!existingItems.isEmpty()) {
            for (CartItem item : existingItems) {
                cart.removeItem(item);
            }
            cartItemRepository.deleteAll(existingItems);
            cartItemRepository.flush();
        }

        return buildCartResponse(cart, List.of(), null, false);
    }

    private Cart lockCartAndEnsureUnlocked(Long userId) {
        Cart cart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found"));

        if (orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(userId, OrderStatus.PENDING).isPresent()) {
            throw new ConflictException(LOCKED_CART_MESSAGE);
        }
        return cart;
    }

    private CartItem locateOwnedItem(List<CartItem> existingItems, Long itemId) {
        for (CartItem item : existingItems) {
            if (itemId.equals(item.getId())) {
                return item;
            }
        }

        if (cartItemRepository.findById(itemId).isPresent()) {
            throw new AccessDeniedException(ACCESS_DENIED_MESSAGE);
        }
        throw new ResourceNotFoundException("Cart item not found");
    }

    private boolean evaluateAvailability(List<CartItem> items) {
        if (items.isEmpty()) {
            return false;
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (CartItem item : items) {
            quantities.put(item.getProductVariant().getId(), item.getQuantity());
        }

        try {
            inventoryService.validateAvailability(quantities);
            return true;
        } catch (ConflictException ex) {
            return false;
        }
    }

    private void validateAddRequest(AddCartItemRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Cart item request is required");
        }
        if (request.variantId() == null || request.variantId() <= 0) {
            throw new BadRequestException("Variant id must be a positive number");
        }
        if (request.quantity() == null || request.quantity() <= 0) {
            throw new BadRequestException("Quantity must be a positive integer");
        }
    }

    private void validateItemId(Long itemId) {
        if (itemId == null || itemId <= 0) {
            throw new BadRequestException("Cart item id must be a positive number");
        }
    }

    private void validateUpdateRequest(UpdateCartItemRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Cart item request is required");
        }
        if (request.quantity() == null || request.quantity() <= 0) {
            throw new BadRequestException("Quantity must be a positive integer");
        }
    }

    CartResponseDTO buildCartResponse(Cart cart, List<CartItem> items, Long pendingOrderId, boolean available) {
        List<CartItem> orderedItems = new ArrayList<>(items);
        orderedItems.sort(Comparator.comparing(CartItem::getId, Comparator.nullsLast(Comparator.naturalOrder())));

        List<CartItemResponseDTO> itemDtos = new ArrayList<>(orderedItems.size());
        BigDecimal cartSubtotal = ZERO_MONEY;

        for (CartItem item : orderedItems) {
            CartItemResponseDTO itemDto = toItemResponse(item);
            itemDtos.add(itemDto);
            cartSubtotal = cartSubtotal.add(itemDto.subtotal());
        }

        cartSubtotal = normalizeMoney(cartSubtotal);
        boolean locked = pendingOrderId != null;

        return new CartResponseDTO(
                cart.getId(),
                itemDtos,
                cartSubtotal,
                locked,
                pendingOrderId,
                available);
    }

    private CartItemResponseDTO toItemResponse(CartItem item) {
        ProductVariant variant = item.getProductVariant();
        Product product = variant.getProduct();
        BigDecimal unitPrice = normalizeMoney(variant.getPrice());
        BigDecimal subtotal = normalizeMoney(unitPrice.multiply(BigDecimal.valueOf(item.getQuantity())));

        return new CartItemResponseDTO(
                item.getId(),
                variant.getId(),
                product.getName(),
                product.getImageUrl(),
                variant.getSize(),
                variant.getFlavor(),
                item.getQuantity(),
                unitPrice,
                subtotal);
    }

    private BigDecimal normalizeMoney(BigDecimal amount) {
        return amount.setScale(MONEY_SCALE, MONEY_ROUNDING);
    }
}
