package com.bluecake.service;

import com.bluecake.dto.inventory.FinishedOrderResponseDTO;
import com.bluecake.dto.inventory.FinishedStockResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.dto.inventory.ProductMovementResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.IngredientMovement;
import com.bluecake.entity.Order;
import com.bluecake.entity.OrderItem;
import com.bluecake.entity.ProductMovement;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.RecipeDetail;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.ProductMovementReason;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.IngredientMovementRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.ProductMovementRepository;
import com.bluecake.repository.ProductVariantRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Business service for inventory: validates manual movements, updates ingredient stock
 * atomically, persists movement history and calculates variant availability.
 */
@Service
public class InventoryService {

    private static final int QUANTITY_SCALE = 3;
    private static final int DESCRIPTION_MAX_LENGTH = 255;
    private static final BigDecimal MAX_AVAILABLE = BigDecimal.valueOf(Integer.MAX_VALUE);
    private static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_UP;
    private static final ZoneId BOGOTA_ZONE = ZoneId.of("America/Bogota");

    private final IngredientRepository ingredientRepository;
    private final IngredientMovementRepository ingredientMovementRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductMovementRepository productMovementRepository;
    private final EntityManager entityManager;

    public InventoryService(
            IngredientRepository ingredientRepository,
            IngredientMovementRepository ingredientMovementRepository,
            ProductVariantRepository productVariantRepository,
            ProductMovementRepository productMovementRepository,
            EntityManager entityManager) {
        this.ingredientRepository = ingredientRepository;
        this.ingredientMovementRepository = ingredientMovementRepository;
        this.productVariantRepository = productVariantRepository;
        this.productMovementRepository = productMovementRepository;
        this.entityManager = entityManager;
    }

    /**
     * Registers an immutable manual movement and updates the ingredient stock in the same
     * transaction. The ingredient row is locked to serialize concurrent movements (RN-082).
     */
    @Transactional
    public IngredientMovementResponseDTO registerManualMovement(IngredientMovementRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Movement request is required");
        }

        validateManualReason(request.getType(), request.getReason());
        BigDecimal quantity = normalizeQuantity(request.getQuantity());
        String description = normalizeDescription(request.getDescription());

        Long ingredientId = request.getIngredientId();
        if (ingredientId == null || ingredientId <= 0) {
            throw new BadRequestException("Ingredient id is required and must be positive");
        }

        Ingredient ingredient = ingredientRepository.findByIdForUpdate(ingredientId)
                .orElseThrow(() -> new ResourceNotFoundException("Ingredient not found"));

        if (ingredient.getUnitOfMeasure() == UnitOfMeasure.UNIT && !isWholeQuantity(quantity)) {
            throw new BadRequestException(
                    "Quantity must be a whole number for ingredients measured in units");
        }

        BigDecimal currentStock = normalizeStock(ingredient.getStock());
        BigDecimal newStock = request.getType() == MovementType.IN
                ? currentStock.add(quantity)
                : currentStock.subtract(quantity);

        if (newStock.signum() < 0) {
            throw new ConflictException("Insufficient stock for the requested outbound movement");
        }

        newStock = newStock.setScale(QUANTITY_SCALE, ROUNDING_MODE);
        double newStockValue = newStock.doubleValue();
        if (!Double.isFinite(newStockValue)) {
            throw new BadRequestException("Resulting stock is outside the supported range");
        }
        // A Double cannot represent every normalized stock value exactly (for example 10^16 + 1).
        // Reject the movement before persisting instead of silently keeping the previous stock.
        if (BigDecimal.valueOf(newStockValue).compareTo(newStock) != 0) {
            throw new BadRequestException(
                    "Resulting stock cannot be represented as a Double without precision loss");
        }
        ingredient.setStock(newStockValue);

        IngredientMovement movement = new IngredientMovement(
                ingredient,
                null,
                request.getType(),
                request.getReason(),
                quantity.doubleValue(),
                description,
                LocalDateTime.now(BOGOTA_ZONE));

        return toResponse(ingredientMovementRepository.save(movement));
    }

    /**
     * Returns the immutable ingredient movement history, newest first.
     */
    @Transactional(readOnly = true)
    public List<IngredientMovementResponseDTO> listIngredientMovements() {
        return ingredientMovementRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Returns the immutable finished-product movement history, newest first.
     */
    @Transactional(readOnly = true)
    public List<ProductMovementResponseDTO> listProductMovements() {
        return productMovementRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(this::toProductMovementResponse)
                .toList();
    }

    /**
     * Returns the current finished stock of every variant and the READY orders that hold it.
     * The stock is read from product_variants; it is not recalculated from movements.
     */
    @Transactional(readOnly = true)
    public List<FinishedStockResponseDTO> listFinishedStock() {
        Map<Long, Map<Long, Integer>> readyOrdersByVariant = new HashMap<>();
        for (ProductMovement movement : productMovementRepository.findAllByOrderByCreatedAtDescIdDesc()) {
            OrderItem item = movement.getOrderItem();
            if (movement.getType() == MovementType.IN
                    && movement.getReason() == ProductMovementReason.PRODUCTION_COMPLETED
                    && item.getOrder().getStatus() == OrderStatus.READY) {
                readyOrdersByVariant
                        .computeIfAbsent(item.getProductVariant().getId(), ignored -> new TreeMap<>())
                        .merge(item.getOrder().getId(), movement.getQuantity(), Integer::sum);
            }
        }

        return productVariantRepository.findAllByOrderByIdAsc().stream()
                .sorted(Comparator
                        .comparing((ProductVariant variant) -> variant.getProduct().getName(),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ProductVariant::getSize, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ProductVariant::getFlavor, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ProductVariant::getId))
                .map(variant -> new FinishedStockResponseDTO(
                        variant.getId(),
                        variant.getProduct().getName(),
                        variant.getSize(),
                        variant.getFlavor(),
                        variant.getFinishedStock(),
                        readyOrdersByVariant
                                .getOrDefault(variant.getId(), Map.<Long, Integer>of())
                                .entrySet().stream()
                                .map(entry -> new FinishedOrderResponseDTO(entry.getKey(), entry.getValue()))
                                .toList()))
                .toList();
    }

    /**
     * Calculates how many units of a variant can be prepared with the current ingredient stock.
     * Returns zero when the variant is not commercially available.
     */
    @Transactional(readOnly = true)
    public int calculateAvailableQuantity(ProductVariant variant) {
        if (variant == null) {
            throw new BadRequestException("Variant is required");
        }
        return availableQuantity(variant);
    }

    /**
     * Loads a variant and calculates its individual availability.
     */
    @Transactional(readOnly = true)
    public int calculateAvailableQuantity(Long variantId) {
        if (variantId == null || variantId <= 0) {
            throw new BadRequestException("Variant id must be positive");
        }
        ProductVariant variant = productVariantRepository.findById(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));
        return availableQuantity(variant);
    }

    /**
     * Validates the accumulated ingredient consumption for the requested variant quantities.
     * The check is read-only: it never modifies stock or creates movements.
     * Configured with {@code noRollbackFor = ConflictException.class} so callers running inside
     * an outer transaction (such as cart reads or item deletions) can catch availability conflicts
     * without marking the enclosing transaction rollback-only.
     */
    @Transactional(readOnly = true, noRollbackFor = ConflictException.class)
    public void validateAvailability(Map<Long, Integer> requestedQuantities) {
        if (requestedQuantities == null || requestedQuantities.isEmpty()) {
            throw new BadRequestException("Requested quantities are required");
        }

        Map<Long, BigDecimal> requiredByIngredient = new HashMap<>();
        Map<Long, Ingredient> ingredientsById = new HashMap<>();

        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Long variantId = entry.getKey();
            Integer quantity = entry.getValue();
            if (variantId == null || variantId <= 0 || quantity == null || quantity <= 0) {
                throw new BadRequestException("Variant id and positive quantity are required");
            }

            ProductVariant variant = productVariantRepository.findById(variantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));
            List<RecipeDetail> details = variant.getRecipeDetails();
            if (!isCommercializable(variant, details)) {
                throw new ConflictException("Variant is not available: " + variantId);
            }

            for (RecipeDetail detail : details) {
                Ingredient ingredient = detail.getIngredient();
                ingredientsById.putIfAbsent(ingredient.getId(), ingredient);
                BigDecimal required = normalize(detail.getQuantity())
                        .multiply(BigDecimal.valueOf(quantity.longValue()))
                        .setScale(QUANTITY_SCALE, ROUNDING_MODE);
                requiredByIngredient.merge(ingredient.getId(), required, BigDecimal::add);
            }
        }

        for (Map.Entry<Long, BigDecimal> entry : requiredByIngredient.entrySet()) {
            Ingredient ingredient = ingredientsById.get(entry.getKey());
            BigDecimal stock = normalize(ingredient.getStock());
            BigDecimal required = entry.getValue().setScale(QUANTITY_SCALE, ROUNDING_MODE);
            if (required.compareTo(stock) > 0) {
                throw new ConflictException(
                        "Insufficient ingredient stock for the requested quantities");
            }
        }
    }

    /**
     * Deducts the aggregated ingredient consumption for an order and records one
     * ORDER_CONFIRMATION movement per ingredient. Ingredient rows are locked in ascending
     * id order before the final stock check so concurrent confirmations cannot oversell.
     */
    @Transactional
    public void deductForOrder(Order order, Map<Long, Integer> requestedQuantities,
                               LocalDateTime createdAt) {
        if (order == null || order.getId() == null || requestedQuantities == null
                || requestedQuantities.isEmpty() || createdAt == null) {
            throw new BadRequestException("Order, quantities and date are required");
        }

        Map<Long, BigDecimal> requiredByIngredient = new HashMap<>();
        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Long variantId = entry.getKey();
            Integer quantity = entry.getValue();
            if (variantId == null || variantId <= 0 || quantity == null || quantity <= 0) {
                throw new BadRequestException("Variant id and positive quantity are required");
            }

            ProductVariant variant = productVariantRepository.findById(variantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));
            List<RecipeDetail> details = variant.getRecipeDetails();
            if (!isVariantValid(variant, details)) {
                throw new ConflictException("Variant is not available: " + variantId);
            }

            for (RecipeDetail detail : details) {
                Ingredient ingredient = detail.getIngredient();
                BigDecimal required = normalize(detail.getQuantity())
                        .multiply(BigDecimal.valueOf(quantity.longValue()))
                        .setScale(QUANTITY_SCALE, ROUNDING_MODE);
                requiredByIngredient.merge(ingredient.getId(), required, BigDecimal::add);
            }
        }

        List<Long> ingredientIds = new ArrayList<>(requiredByIngredient.keySet());
        ingredientIds.sort(Long::compareTo);
        Map<Long, Ingredient> lockedIngredients = new HashMap<>();
        for (Long ingredientId : ingredientIds) {
            Ingredient ingredient = ingredientRepository.findByIdForUpdate(ingredientId)
                    .orElseThrow(() -> new ResourceNotFoundException("Ingredient not found"));
            // The variant EntityGraph may have loaded the ingredient before the lock. A locking
            // refresh bypasses the transaction's older repeatable-read snapshot and reloads the
            // current committed stock while the row lock is held.
            entityManager.refresh(ingredient, LockModeType.PESSIMISTIC_WRITE);
            if (!Boolean.TRUE.equals(ingredient.getActive()) || !hasValidStock(ingredient)) {
                throw new ConflictException("Ingredient is not available: " + ingredientId);
            }
            lockedIngredients.put(ingredientId, ingredient);
        }

        Map<Long, Double> movementQuantities = new HashMap<>();
        for (Long ingredientId : ingredientIds) {
            Ingredient ingredient = lockedIngredients.get(ingredientId);
            BigDecimal required = requiredByIngredient.get(ingredientId)
                    .setScale(QUANTITY_SCALE, ROUNDING_MODE);
            if (required.compareTo(normalizeStock(ingredient.getStock())) > 0) {
                throw new ConflictException(
                        "Insufficient ingredient stock for the requested quantities");
            }

            double movementQuantity = required.doubleValue();
            if (!Double.isFinite(movementQuantity)
                    || BigDecimal.valueOf(movementQuantity).compareTo(required) != 0) {
                throw new ConflictException(
                        "Aggregated ingredient quantity cannot be represented as a Double without precision loss");
            }
            movementQuantities.put(ingredientId, movementQuantity);
        }

        for (Long ingredientId : ingredientIds) {
            Ingredient ingredient = lockedIngredients.get(ingredientId);
            BigDecimal required = requiredByIngredient.get(ingredientId)
                    .setScale(QUANTITY_SCALE, ROUNDING_MODE);
            BigDecimal newStock = normalizeStock(ingredient.getStock())
                    .subtract(required)
                    .setScale(QUANTITY_SCALE, ROUNDING_MODE);
            if (newStock.signum() < 0) {
                throw new ConflictException("Ingredient stock cannot become negative");
            }

            double newStockValue = newStock.doubleValue();
            if (!Double.isFinite(newStockValue)
                    || BigDecimal.valueOf(newStockValue).compareTo(newStock) != 0) {
                throw new ConflictException(
                        "Resulting stock cannot be represented as a Double without precision loss");
            }
            ingredient.setStock(newStockValue);

            IngredientMovement movement = new IngredientMovement(
                    ingredient,
                    order,
                    MovementType.OUT,
                    IngredientMovementReason.ORDER_CONFIRMATION,
                    movementQuantities.get(ingredientId),
                    "Order confirmation #" + order.getId(),
                    createdAt);
            ingredientMovementRepository.save(movement);
        }
    }

    @Transactional
    public void restoreForCancelledOrder(Order order, LocalDateTime cancelledAt) {
        List<IngredientMovement> originalMovements = ingredientMovementRepository.findByOrderIdAndTypeAndReason(
                order.getId(), MovementType.OUT, IngredientMovementReason.ORDER_CONFIRMATION);
        if (originalMovements.isEmpty()) {
            throw new ConflictException("Confirmed order has no inventory movements to restore");
        }

        // Use the recorded consumption, ordered by ingredient ID as in confirmation.
        Map<Long, BigDecimal> quantities = new TreeMap<>();
        for (IngredientMovement movement : originalMovements) {
            BigDecimal quantity = normalizeQuantity(movement.getQuantity());
            quantities.merge(movement.getIngredient().getId(), quantity, BigDecimal::add);
        }

        for (Map.Entry<Long, BigDecimal> entry : quantities.entrySet()) {
            Ingredient ingredient = ingredientRepository.findByIdForUpdate(entry.getKey())
                    .orElseThrow(() -> new ConflictException("Ingredient to restore was not found"));
            entityManager.refresh(ingredient, LockModeType.PESSIMISTIC_WRITE);
            BigDecimal quantity = entry.getValue();
            if (!hasValidStock(ingredient)
                    || (ingredient.getUnitOfMeasure() == UnitOfMeasure.UNIT && !isWholeQuantity(quantity))) {
                throw new ConflictException("Ingredient stock or original consumption is invalid");
            }

            BigDecimal restoredStock = normalizeStock(ingredient.getStock()).add(quantity);
            double stockValue = restoredStock.doubleValue();
            if (!Double.isFinite(stockValue) || BigDecimal.valueOf(stockValue).compareTo(restoredStock) != 0) {
                throw new BadRequestException("Resulting stock cannot be represented as a Double without precision loss");
            }
            double movementValue = quantity.doubleValue();
            if (!Double.isFinite(movementValue) || BigDecimal.valueOf(movementValue).compareTo(quantity) != 0) {
                throw new ConflictException("Restored ingredient quantity cannot be represented as a Double without precision loss");
            }

            ingredient.setStock(stockValue);
            ingredientMovementRepository.save(new IngredientMovement(
                    ingredient, order, MovementType.IN, IngredientMovementReason.ORDER_CANCELLATION,
                    movementValue, "Order cancellation #" + order.getId(), cancelledAt));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFinishedProducts(Order order, ProductMovementReason reason, LocalDateTime now) {
        boolean production = reason == ProductMovementReason.PRODUCTION_COMPLETED;
        List<OrderItem> orderItems = order.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProductVariant().getId()))
                .toList();
        if (orderItems.isEmpty()) {
            throw new ConflictException("Order has no items");
        }

        List<ProductMovement> movements = productMovementRepository.findAllByOrderItemOrderId(order.getId());
        if (production) {
            if (!movements.isEmpty()) {
                throw new ConflictException("Finished products were already recorded for this order");
            }
        } else {
            validateProductionForShipment(orderItems, movements);
        }

        // The order is locked by the caller. Update shared variant rows in a consistent ID order.
        for (OrderItem item : orderItems) {
            int quantity = item.getQuantity();
            if (quantity <= 0) {
                throw new ConflictException("Order item quantity is invalid");
            }
            int delta = production ? quantity : -quantity;
            int minimum = production ? 0 : quantity;
            int maximum = production ? Integer.MAX_VALUE - quantity : Integer.MAX_VALUE;
            if (productVariantRepository.adjustFinishedStock(item.getProductVariant().getId(), delta, minimum, maximum) != 1) {
                throw new ConflictException("Finished stock cannot be updated for this order");
            }

            MovementType type = production ? MovementType.IN : MovementType.OUT;
            String description = (production ? "Production completed for order #" : "Shipment for order #") + order.getId();
            productMovementRepository.save(new ProductMovement(item, type, reason, quantity, description, now));
        }
    }

    private void validateProductionForShipment(List<OrderItem> items, List<ProductMovement> movements) {
        Map<Long, Integer> preparedQuantities = new HashMap<>();
        for (ProductMovement movement : movements) {
            if (movement.getType() != MovementType.IN
                    || movement.getReason() != ProductMovementReason.PRODUCTION_COMPLETED
                    || preparedQuantities.putIfAbsent(movement.getOrderItem().getId(), movement.getQuantity()) != null) {
                throw new ConflictException("Finished product history is inconsistent for this order");
            }
        }
        for (OrderItem item : items) {
            if (!item.getQuantity().equals(preparedQuantities.get(item.getId()))) {
                throw new ConflictException("Order does not have all of its finished products recorded");
            }
        }
    }

    private int availableQuantity(ProductVariant variant) {
        List<RecipeDetail> details = variant.getRecipeDetails();
        if (!isCommercializable(variant, details)) {
            return 0;
        }

        // The ingredient with the lowest capacity determines the number of portions.
        BigDecimal capacity = MAX_AVAILABLE;
        for (RecipeDetail detail : details) {
            BigDecimal stock = normalize(detail.getIngredient().getStock());
            BigDecimal needed = normalize(detail.getQuantity());
            capacity = capacity.min(stock.divide(needed, 0, RoundingMode.DOWN));
        }
        return capacity.min(MAX_AVAILABLE).intValueExact();
    }

    public boolean hasValidRecipe(ProductVariant variant) {
        return hasValidRecipe(variant.getRecipeDetails());
    }

    private boolean isCommercializable(ProductVariant variant, List<RecipeDetail> details) {
        return isVariantValid(variant, details)
                && details.stream().map(RecipeDetail::getIngredient).allMatch(this::hasValidStock);
    }

    private boolean isVariantValid(ProductVariant variant, List<RecipeDetail> details) {
        return Boolean.TRUE.equals(variant.getActive())
                && variant.getProduct() != null
                && Boolean.TRUE.equals(variant.getProduct().getActive())
                && hasValidRecipe(details);
    }

    private boolean hasValidRecipe(List<RecipeDetail> details) {
        if (details.isEmpty()) {
            return false;
        }

        for (RecipeDetail detail : details) {
            Ingredient ingredient = detail.getIngredient();
            if (ingredient == null || !Boolean.TRUE.equals(ingredient.getActive())
                    || !isNonNegative(detail.getQuantity())) {
                return false;
            }

            BigDecimal needed = normalize(detail.getQuantity());
            if (needed.signum() <= 0 || (ingredient.getUnitOfMeasure() == UnitOfMeasure.UNIT
                    && !isWholeQuantity(needed))) {
                return false;
            }
        }
        return true;
    }

    private boolean hasValidStock(Ingredient ingredient) {
        return isNonNegative(ingredient.getStock())
                && (ingredient.getUnitOfMeasure() != UnitOfMeasure.UNIT
                    || isWholeQuantity(normalize(ingredient.getStock())));
    }

    private BigDecimal normalize(double value) {
        return BigDecimal.valueOf(value).setScale(QUANTITY_SCALE, ROUNDING_MODE);
    }

    private boolean isNonNegative(Double value) {
        return value != null && Double.isFinite(value) && value >= 0;
    }

    private void validateManualReason(MovementType type, IngredientMovementReason reason) {
        if (type == null || reason == null) {
            throw new BadRequestException("Movement type and reason are required");
        }

        if (reason == IngredientMovementReason.ORDER_CONFIRMATION
                || reason == IngredientMovementReason.ORDER_CANCELLATION) {
            throw new BadRequestException(
                    "Order movements are automatic and cannot be registered manually");
        }

        boolean allowed = switch (type) {
            case IN -> reason == IngredientMovementReason.RESTOCK
                    || reason == IngredientMovementReason.ADJUSTMENT;
            case OUT -> reason == IngredientMovementReason.ADJUSTMENT
                    || reason == IngredientMovementReason.WASTE;
        };

        if (!allowed) {
            throw new BadRequestException(
                    "Movement type and reason combination is not allowed for manual movements");
        }
    }

    private BigDecimal normalizeQuantity(Double value) {
        if (value == null) {
            throw new BadRequestException("Quantity is required");
        }
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new BadRequestException("Quantity must be a finite positive number");
        }

        BigDecimal decimal = BigDecimal.valueOf(value);
        if (decimal.stripTrailingZeros().scale() > QUANTITY_SCALE) {
            throw new BadRequestException("Quantity must not have more than 3 decimal places");
        }

        BigDecimal normalized = decimal.setScale(QUANTITY_SCALE, ROUNDING_MODE);
        if (normalized.signum() <= 0) {
            throw new BadRequestException("Quantity must be greater than zero");
        }
        return normalized;
    }

    private BigDecimal normalizeStock(Double stock) {
        if (stock == null || !Double.isFinite(stock)) {
            return BigDecimal.ZERO.setScale(QUANTITY_SCALE, ROUNDING_MODE);
        }
        return BigDecimal.valueOf(stock).setScale(QUANTITY_SCALE, ROUNDING_MODE);
    }

    private boolean isWholeQuantity(BigDecimal quantity) {
        return quantity.stripTrailingZeros().scale() <= 0;
    }

    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            throw new BadRequestException("Description is required");
        }

        String normalized = description.trim();
        if (normalized.length() > DESCRIPTION_MAX_LENGTH) {
            throw new BadRequestException("Description must not exceed 255 characters");
        }
        return normalized;
    }

    private ProductMovementResponseDTO toProductMovementResponse(ProductMovement movement) {
        OrderItem item = movement.getOrderItem();
        return new ProductMovementResponseDTO(
                movement.getId(),
                item.getId(),
                item.getOrder().getId(),
                item.getProductVariant().getId(),
                item.getProductName(),
                item.getSize(),
                item.getFlavor(),
                movement.getType(),
                movement.getReason(),
                movement.getQuantity(),
                movement.getDescription(),
                movement.getCreatedAt());
    }

    private IngredientMovementResponseDTO toResponse(IngredientMovement movement) {
        Ingredient ingredient = movement.getIngredient();
        Long orderId = movement.getOrder() == null ? null : movement.getOrder().getId();

        return new IngredientMovementResponseDTO(
                movement.getId(),
                ingredient.getId(),
                ingredient.getName(),
                ingredient.getUnitOfMeasure(),
                orderId,
                movement.getType(),
                movement.getReason(),
                movement.getQuantity(),
                movement.getDescription(),
                movement.getCreatedAt());
    }
}
