package com.bluecake.service;

import com.bluecake.dto.inventory.FinishedStockResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.dto.inventory.ProductMovementResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.IngredientMovement;
import com.bluecake.entity.Order;
import com.bluecake.entity.OrderItem;
import com.bluecake.entity.Product;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private IngredientRepository ingredientRepository;

    @Mock
    private IngredientMovementRepository ingredientMovementRepository;

    @Mock
    private ProductVariantRepository productVariantRepository;

    @Mock
    private ProductMovementRepository productMovementRepository;

    @Mock
    private jakarta.persistence.EntityManager entityManager;

    @InjectMocks
    private InventoryService inventoryService;

    @BeforeEach
    void stubMovementPersistence() {
        lenient().when(ingredientMovementRepository.save(any(IngredientMovement.class)))
                .thenAnswer(invocation -> {
                    IngredientMovement movement = invocation.getArgument(0);
                    ReflectionTestUtils.setField(movement, "id", 77L);
                    return movement;
                });
    }

    @Test
    void restockInShouldIncreaseStockAndPersistNormalizedMovement() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 1000.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        IngredientMovementResponseDTO response = inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 250.5,
                        "  Compra de harina  "));

        assertEquals(1250.5, ingredient.getStock());
        assertEquals(77L, response.getId());
        assertEquals(1L, response.getIngredientId());
        assertEquals("Harina", response.getIngredientName());
        assertEquals(UnitOfMeasure.GRAM, response.getUnitOfMeasure());
        assertNull(response.getOrderId());
        assertEquals(MovementType.IN, response.getType());
        assertEquals(IngredientMovementReason.RESTOCK, response.getReason());
        assertEquals(250.5, response.getQuantity());
        assertEquals("Compra de harina", response.getDescription());
        assertNotNull(response.getCreatedAt());

        ArgumentCaptor<IngredientMovement> captor = ArgumentCaptor.forClass(IngredientMovement.class);
        verify(ingredientMovementRepository).save(captor.capture());
        IngredientMovement saved = captor.getValue();
        assertNull(saved.getOrder());
        assertEquals(250.5, saved.getQuantity());
        assertEquals("Compra de harina", saved.getDescription());
        assertNotNull(saved.getCreatedAt());
        verify(ingredientRepository, never()).save(any());
    }

    @Test
    void inboundAdjustmentShouldIncreaseStock() {
        Ingredient ingredient = buildIngredient(1L, "Azúcar", UnitOfMeasure.GRAM, 10.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.ADJUSTMENT, 2.125, "Conteo físico"));

        assertEquals(12.125, ingredient.getStock());
    }

    @Test
    void outboundAdjustmentShouldDecreaseStock() {
        Ingredient ingredient = buildIngredient(1L, "Azúcar", UnitOfMeasure.GRAM, 10.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        inventoryService.registerManualMovement(
                request(1L, MovementType.OUT, IngredientMovementReason.ADJUSTMENT, 2.5, "Conteo físico"));

        assertEquals(7.5, ingredient.getStock());
    }

    @Test
    void wasteOutShouldDecreaseStock() {
        Ingredient ingredient = buildIngredient(1L, "Leche", UnitOfMeasure.MILLILITER, 5.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        inventoryService.registerManualMovement(
                request(1L, MovementType.OUT, IngredientMovementReason.WASTE, 1.25, "Producto derramado"));

        assertEquals(3.75, ingredient.getStock());
    }

    @Test
    void outboundMovementEqualToStockShouldLeaveZero() {
        Ingredient ingredient = buildIngredient(1L, "Huevo", UnitOfMeasure.UNIT, 10.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        inventoryService.registerManualMovement(
                request(1L, MovementType.OUT, IngredientMovementReason.WASTE, 10.0, "Rotura total"));

        assertEquals(0.0, ingredient.getStock());
    }

    @Test
    void outboundMovementBeyondStockShouldThrowConflictWithoutPersisting() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 10.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        assertThrows(ConflictException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.OUT, IngredientMovementReason.WASTE, 10.001, "Pérdida")));

        assertEquals(10.0, ingredient.getStock());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void orderReasonsShouldBeRejectedBeforeLockingTheIngredient() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.ORDER_CONFIRMATION, 5.0, "Pedido")));
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.OUT, IngredientMovementReason.ORDER_CANCELLATION, 5.0, "Pedido")));

        verifyNoInteractions(ingredientRepository, ingredientMovementRepository);
    }

    @Test
    void disallowedTypeAndReasonCombinationsShouldBeRejected() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.WASTE, 5.0, "Combinación inválida")));
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.OUT, IngredientMovementReason.RESTOCK, 5.0, "Combinación inválida")));

        verifyNoInteractions(ingredientRepository, ingredientMovementRepository);
    }

    @Test
    void nullTypeOrReasonShouldBeRejected() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, null, IngredientMovementReason.RESTOCK, 5.0, "Sin tipo")));
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, null, 5.0, "Sin motivo")));
    }

    @Test
    void missingQuantityShouldBeRejected() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, null, "Sin cantidad")));
    }

    @Test
    void zeroAndNegativeQuantitiesShouldBeRejected() {
        for (double quantity : new double[]{0.0, -0.001, -5.0}) {
            assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                    request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, quantity, "Inválida")),
                    "Quantity " + quantity + " should be rejected");
        }
    }

    @Test
    void nonFiniteQuantitiesShouldBeRejected() {
        for (double quantity : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                    request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, quantity, "No finita")),
                    "Quantity " + quantity + " should be rejected");
        }
    }

    @Test
    void moreThanThreeDecimalsShouldBeRejected() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 1.0005, "Precisión excesiva")));
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 0.0004, "Se redondea a cero")));
    }

    @Test
    void fractionalQuantityForUnitIngredientShouldBeRejected() {
        Ingredient ingredient = buildIngredient(1L, "Huevo", UnitOfMeasure.UNIT, 12.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 2.5, "Media unidad")));

        assertEquals(12.0, ingredient.getStock());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void wholeQuantityForUnitIngredientShouldBeAccepted() {
        Ingredient ingredient = buildIngredient(1L, "Huevo", UnitOfMeasure.UNIT, 12.0);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        IngredientMovementResponseDTO response = inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 3.0, "Docena"));

        assertEquals(15.0, ingredient.getStock());
        assertEquals(3.0, response.getQuantity());
    }

    @Test
    void missingIngredientShouldThrowNotFound() {
        when(ingredientRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> inventoryService.registerManualMovement(
                request(99L, MovementType.IN, IngredientMovementReason.RESTOCK, 1.0, "Sin ingrediente")));

        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void stockArithmeticShouldUseBigDecimalNormalization() {
        Ingredient ingredient = buildIngredient(1L, "Esencia", UnitOfMeasure.MILLILITER, 0.2);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 0.1, "Suma decimal"));

        assertEquals(0.3, ingredient.getStock());
    }

    @Test
    void stockValueThatCannotBeRepresentedAsDoubleShouldBeRejectedWithoutPersisting() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 1.0E16);
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ingredient));

        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 1.0,
                        "Entrada que perdería precisión")));

        assertEquals(1.0E16, ingredient.getStock());
        verify(ingredientMovementRepository, never()).save(any());
        verify(ingredientRepository, never()).save(any());
    }

    @Test
    void blankDescriptionShouldBeRejected() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(
                request(1L, MovementType.IN, IngredientMovementReason.RESTOCK, 1.0, "   ")));
    }

    @Test
    void nullRequestShouldBeRejected() {
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(null));
    }

    @Test
    void availableQuantityShouldBeLimitedByTheScarcestIngredient() {
        Ingredient flour = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 100.0);
        Ingredient sugar = buildIngredient(2L, "Azúcar", UnitOfMeasure.GRAM, 100.0);
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, true, product,
                buildDetail(1L, flour, 30.0),
                buildDetail(2L, sugar, 40.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(2, inventoryService.calculateAvailableQuantity(1L));
        assertEquals(100.0, flour.getStock());
        assertEquals(100.0, sugar.getStock());
        verify(ingredientRepository, never()).save(any());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void availableQuantityShouldReturnZeroWhenProductIsInactive() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 100.0);
        Product product = buildProduct(10L, false);
        ProductVariant variant = buildVariant(1L, true, product, buildDetail(1L, ingredient, 10.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(0, inventoryService.calculateAvailableQuantity(1L));
    }

    @Test
    void availableQuantityShouldReturnZeroWhenVariantIsInactive() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 100.0);
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, false, product, buildDetail(1L, ingredient, 10.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(0, inventoryService.calculateAvailableQuantity(1L));
    }

    @Test
    void availableQuantityShouldReturnZeroForEmptyRecipe() {
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, true, product);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(0, inventoryService.calculateAvailableQuantity(1L));
    }

    @Test
    void availableQuantityShouldReturnZeroWhenIngredientIsInactive() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 100.0);
        ingredient.setActive(false);
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, true, product, buildDetail(1L, ingredient, 10.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(0, inventoryService.calculateAvailableQuantity(1L));
    }

    @Test
    void availableQuantityShouldReturnZeroForFractionalUnitRecipe() {
        Ingredient eggs = buildIngredient(1L, "Huevo", UnitOfMeasure.UNIT, 12.0);
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, true, product, buildDetail(1L, eggs, 2.5));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(0, inventoryService.calculateAvailableQuantity(1L));
    }

    @Test
    void availableQuantityShouldReturnZeroWhenStockIsZero() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 0.0);
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, true, product, buildDetail(1L, ingredient, 10.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertEquals(0, inventoryService.calculateAvailableQuantity(1L));
    }

    @Test
    void availableQuantityShouldThrowNotFoundWhenVariantDoesNotExist() {
        when(productVariantRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> inventoryService.calculateAvailableQuantity(99L));
    }

    @Test
    void validateAvailabilityShouldAccumulateSharedIngredientConsumption() {
        Ingredient shared = buildIngredient(1L, "Cacao", UnitOfMeasure.GRAM, 10.0);
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product, buildDetail(1L, shared, 2.0));
        ProductVariant second = buildVariant(2L, true, product, buildDetail(2L, shared, 3.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(first));
        when(productVariantRepository.findById(2L)).thenReturn(Optional.of(second));

        // 2 x 2 + 1 x 3 = 7 units of the shared ingredient, below the stock of 10.
        inventoryService.validateAvailability(Map.of(1L, 2, 2L, 1));

        // Exactly 10 units is still valid.
        inventoryService.validateAvailability(Map.of(1L, 2, 2L, 2));
        assertEquals(10.0, shared.getStock());
        verify(ingredientRepository, never()).save(any());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void validateAvailabilityShouldRejectSharedConsumptionExceedingStock() {
        Ingredient shared = buildIngredient(1L, "Cacao", UnitOfMeasure.GRAM, 6.0);
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product, buildDetail(1L, shared, 2.0));
        ProductVariant second = buildVariant(2L, true, product, buildDetail(2L, shared, 3.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(first));
        when(productVariantRepository.findById(2L)).thenReturn(Optional.of(second));

        // 2 x 2 + 1 x 3 = 7 units, above the stock of 6.
        assertThrows(ConflictException.class,
                () -> inventoryService.validateAvailability(Map.of(1L, 2, 2L, 1)));

        assertEquals(6.0, shared.getStock());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void validateAvailabilityShouldCheckDistinctIngredientsIndependently() {
        Ingredient flour = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 10.0);
        Ingredient milk = buildIngredient(2L, "Leche", UnitOfMeasure.MILLILITER, 5.0);
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product, buildDetail(1L, flour, 2.0));
        ProductVariant second = buildVariant(2L, true, product, buildDetail(2L, milk, 1.0));
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(first));
        when(productVariantRepository.findById(2L)).thenReturn(Optional.of(second));

        inventoryService.validateAvailability(Map.of(1L, 2, 2L, 2));

        assertThrows(ConflictException.class,
                () -> inventoryService.validateAvailability(Map.of(1L, 6, 2L, 2)));
    }

    @Test
    void validateAvailabilityShouldRejectInvalidRequests() {
        assertThrows(BadRequestException.class, () -> inventoryService.validateAvailability(null));
        assertThrows(BadRequestException.class, () -> inventoryService.validateAvailability(Map.of()));
        assertThrows(BadRequestException.class,
                () -> inventoryService.validateAvailability(Map.of(1L, 0)));
        assertThrows(BadRequestException.class,
                () -> inventoryService.validateAvailability(Map.of(1L, -1)));

        Map<Long, Integer> nullVariant = new HashMap<>();
        nullVariant.put(null, 1);
        assertThrows(BadRequestException.class,
                () -> inventoryService.validateAvailability(nullVariant));

        Map<Long, Integer> nullQuantity = new HashMap<>();
        nullQuantity.put(1L, null);
        assertThrows(BadRequestException.class,
                () -> inventoryService.validateAvailability(nullQuantity));
    }

    @Test
    void validateAvailabilityShouldThrowNotFoundWhenVariantDoesNotExist() {
        when(productVariantRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> inventoryService.validateAvailability(Map.of(99L, 1)));
    }

    @Test
    void validateAvailabilityShouldRejectNonCommercializableVariant() {
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, true, product);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertThrows(ConflictException.class,
                () -> inventoryService.validateAvailability(Map.of(1L, 1)));
    }

    @Test
    void deductForOrderShouldAggregateSharedIngredientAndCreateOrderMovement() {
        Ingredient shared = buildIngredient(1L, "Cacao", UnitOfMeasure.GRAM, 10.0);
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product, buildDetail(1L, shared, 2.0));
        ProductVariant second = buildVariant(2L, true, product, buildDetail(2L, shared, 3.0));
        Order order = buildOrder(5L);
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 12, 0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(first));
        when(productVariantRepository.findById(2L)).thenReturn(Optional.of(second));
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(shared));

        // 2 x 2 + 1 x 3 = 7 units of the shared ingredient.
        inventoryService.deductForOrder(order, Map.of(1L, 2, 2L, 1), now);

        assertEquals(3.0, shared.getStock());
        ArgumentCaptor<IngredientMovement> captor = ArgumentCaptor.forClass(IngredientMovement.class);
        verify(ingredientMovementRepository).save(captor.capture());
        IngredientMovement movement = captor.getValue();
        assertEquals(shared, movement.getIngredient());
        assertEquals(order, movement.getOrder());
        assertEquals(MovementType.OUT, movement.getType());
        assertEquals(IngredientMovementReason.ORDER_CONFIRMATION, movement.getReason());
        assertEquals(7.0, movement.getQuantity());
        assertEquals("Order confirmation #5", movement.getDescription());
        assertEquals(now, movement.getCreatedAt());
        verify(ingredientRepository, never()).save(any());
    }

    @Test
    void deductForOrderShouldRejectInsufficientStockWithoutChanges() {
        Ingredient shared = buildIngredient(1L, "Cacao", UnitOfMeasure.GRAM, 6.0);
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product, buildDetail(1L, shared, 2.0));
        ProductVariant second = buildVariant(2L, true, product, buildDetail(2L, shared, 3.0));
        Order order = buildOrder(5L);
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 12, 0);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(first));
        when(productVariantRepository.findById(2L)).thenReturn(Optional.of(second));
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(shared));

        assertThrows(ConflictException.class, () -> inventoryService.deductForOrder(
                order, Map.of(1L, 2, 2L, 1), now));

        assertEquals(6.0, shared.getStock());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void deductForOrderShouldRejectAggregatedQuantityThatLosesPrecisionAsDouble() {
        Ingredient shared = buildIngredient(1L, "Cacao", UnitOfMeasure.GRAM, 1.0E15 + 1.0);
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product,
                buildDetail(1L, shared, 1.0E15));
        ProductVariant second = buildVariant(2L, true, product,
                buildDetail(2L, shared, 0.001));
        Order order = buildOrder(5L);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(first));
        when(productVariantRepository.findById(2L)).thenReturn(Optional.of(second));
        when(ingredientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(shared));

        // 1000000000000000.000 + 0.001 cannot be represented as a Double without losing 0.001.
        assertThrows(ConflictException.class, () -> inventoryService.deductForOrder(
                order, Map.of(1L, 1, 2L, 1), LocalDateTime.of(2026, 12, 15, 12, 0)));

        assertEquals(1.0E15 + 1.0, shared.getStock());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void deductForOrderShouldRejectNonCommercializableVariant() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 10.0);
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(1L, false, product, buildDetail(1L, ingredient, 2.0));
        Order order = buildOrder(5L);
        when(productVariantRepository.findById(1L)).thenReturn(Optional.of(variant));

        assertThrows(ConflictException.class, () -> inventoryService.deductForOrder(
                order, Map.of(1L, 1), LocalDateTime.of(2026, 12, 15, 12, 0)));

        assertEquals(10.0, ingredient.getStock());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void listIngredientMovementsShouldMapManualAndAutomaticAttempts() {
        Ingredient ingredient = buildIngredient(1L, "Harina", UnitOfMeasure.GRAM, 100.0);
        Order order = buildOrder(10L, OrderStatus.CONFIRMED);
        LocalDateTime firstDate = LocalDateTime.of(2026, 12, 15, 10, 0);
        LocalDateTime secondDate = LocalDateTime.of(2026, 12, 15, 11, 0);
        IngredientMovement automatic = buildIngredientMovement(2L, ingredient, order,
                MovementType.OUT, IngredientMovementReason.ORDER_CONFIRMATION, 2.5,
                "Order confirmation #10", firstDate);
        IngredientMovement manual = buildIngredientMovement(1L, ingredient, null,
                MovementType.IN, IngredientMovementReason.RESTOCK, 5.0, "Compra", secondDate);
        when(ingredientMovementRepository.findAllByOrderByCreatedAtDescIdDesc())
                .thenReturn(List.of(manual, automatic));

        List<IngredientMovementResponseDTO> result = inventoryService.listIngredientMovements();

        assertEquals(2, result.size());
        assertNull(result.get(0).getOrderId());
        assertEquals(MovementType.IN, result.get(0).getType());
        assertEquals(IngredientMovementReason.RESTOCK, result.get(0).getReason());
        assertEquals("Harina", result.get(0).getIngredientName());
        assertEquals(UnitOfMeasure.GRAM, result.get(0).getUnitOfMeasure());
        assertEquals(5.0, result.get(0).getQuantity());
        assertEquals(secondDate, result.get(0).getCreatedAt());
        assertEquals(10L, result.get(1).getOrderId());
        assertEquals(MovementType.OUT, result.get(1).getType());
        assertEquals(IngredientMovementReason.ORDER_CONFIRMATION, result.get(1).getReason());
        verify(ingredientMovementRepository, never()).save(any());
    }

    @Test
    void listProductMovementsShouldUseHistoricalOrderItemData() {
        Product product = buildProduct(10L, true);
        ProductVariant variant = buildVariant(11L, true, product);
        Order order = buildOrder(20L, OrderStatus.READY);
        OrderItem item = buildOrderItem(30L, variant, "Torta histórica", "Grande", "Vainilla", 2);
        order.addItem(item);
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 15, 12, 0);
        ProductMovement movement = buildProductMovement(40L, item, MovementType.IN,
                ProductMovementReason.PRODUCTION_COMPLETED, 2, "Producción completada", createdAt);
        when(productMovementRepository.findAllByOrderByCreatedAtDescIdDesc())
                .thenReturn(List.of(movement));

        List<ProductMovementResponseDTO> result = inventoryService.listProductMovements();

        assertEquals(1, result.size());
        ProductMovementResponseDTO dto = result.get(0);
        assertEquals(40L, dto.id());
        assertEquals(30L, dto.orderItemId());
        assertEquals(20L, dto.orderId());
        assertEquals(11L, dto.variantId());
        assertEquals("Torta histórica", dto.productName());
        assertEquals("Grande", dto.size());
        assertEquals("Vainilla", dto.flavor());
        assertEquals(MovementType.IN, dto.type());
        assertEquals(ProductMovementReason.PRODUCTION_COMPLETED, dto.reason());
        assertEquals(2, dto.quantity());
        assertEquals(createdAt, dto.createdAt());
        verify(productMovementRepository, never()).save(any());
    }

    @Test
    void listFinishedStockShouldUseCurrentStockAndOnlyReadyOrders() {
        Product product = buildProduct(10L, true);
        ProductVariant first = buildVariant(1L, true, product);
        first.setSize("Grande");
        first.setFlavor("Chocolate");
        first.setFinishedStock(5);
        ProductVariant second = buildVariant(2L, true, product);
        second.setSize("Mediana");
        second.setFlavor("Vainilla");
        second.setFinishedStock(0);

        Order readyOne = buildOrder(100L, OrderStatus.READY);
        OrderItem firstItem = buildOrderItem(11L, first, "Torta", "Grande", "Chocolate", 2);
        readyOne.addItem(firstItem);
        Order readyTwo = buildOrder(101L, OrderStatus.READY);
        OrderItem secondItem = buildOrderItem(12L, first, "Torta", "Grande", "Chocolate", 1);
        readyTwo.addItem(secondItem);
        Order shipped = buildOrder(102L, OrderStatus.SHIPPED);
        OrderItem shippedItem = buildOrderItem(13L, first, "Torta", "Grande", "Chocolate", 3);
        shipped.addItem(shippedItem);
        Order readyThree = buildOrder(103L, OrderStatus.READY);
        OrderItem thirdItem = buildOrderItem(14L, second, "Torta", "Mediana", "Vainilla", 4);
        readyThree.addItem(thirdItem);

        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 12, 0);
        when(productMovementRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(
                buildProductMovement(21L, firstItem, MovementType.IN,
                        ProductMovementReason.PRODUCTION_COMPLETED, 2, "Producción", now),
                buildProductMovement(22L, secondItem, MovementType.IN,
                        ProductMovementReason.PRODUCTION_COMPLETED, 1, "Producción", now),
                buildProductMovement(23L, shippedItem, MovementType.IN,
                        ProductMovementReason.PRODUCTION_COMPLETED, 3, "Producción", now),
                buildProductMovement(24L, thirdItem, MovementType.IN,
                        ProductMovementReason.PRODUCTION_COMPLETED, 4, "Producción", now)));
        when(productVariantRepository.findAllByOrderByIdAsc()).thenReturn(List.of(first, second));

        List<FinishedStockResponseDTO> result = inventoryService.listFinishedStock();

        assertEquals(2, result.size());
        FinishedStockResponseDTO firstResult = result.get(0);
        assertEquals(1L, firstResult.variantId());
        assertEquals(5, firstResult.finishedStock());
        assertEquals(2, firstResult.orders().size());
        assertEquals(100L, firstResult.orders().get(0).orderId());
        assertEquals(2, firstResult.orders().get(0).quantity());
        assertEquals(101L, firstResult.orders().get(1).orderId());
        assertEquals(1, firstResult.orders().get(1).quantity());

        FinishedStockResponseDTO secondResult = result.get(1);
        assertEquals(2L, secondResult.variantId());
        assertEquals(0, secondResult.finishedStock());
        assertEquals(1, secondResult.orders().size());
        assertEquals(103L, secondResult.orders().get(0).orderId());
        assertEquals(4, secondResult.orders().get(0).quantity());
        verify(productMovementRepository, never()).save(any());
        verify(productVariantRepository, never()).save(any());
    }

    private Order buildOrder(Long id) {
        return buildOrder(id, OrderStatus.PENDING);
    }

    private Order buildOrder(Long id, OrderStatus status) {
        Order order = new Order();
        ReflectionTestUtils.setField(order, "id", id);
        order.setStatus(status);
        return order;
    }

    private OrderItem buildOrderItem(Long id, ProductVariant variant, String productName,
                                     String size, String flavor, int quantity) {
        OrderItem item = new OrderItem();
        ReflectionTestUtils.setField(item, "id", id);
        item.setProductVariant(variant);
        item.setProductName(productName);
        item.setSize(size);
        item.setFlavor(flavor);
        item.setQuantity(quantity);
        item.setUnitPrice(new BigDecimal("50000.00"));
        return item;
    }

    private ProductMovement buildProductMovement(Long id, OrderItem item, MovementType type,
                                                  ProductMovementReason reason, int quantity,
                                                  String description, LocalDateTime createdAt) {
        ProductMovement movement = new ProductMovement(item, type, reason, quantity, description, createdAt);
        ReflectionTestUtils.setField(movement, "id", id);
        return movement;
    }

    private IngredientMovement buildIngredientMovement(Long id, Ingredient ingredient, Order order,
                                                        MovementType type,
                                                        IngredientMovementReason reason,
                                                        double quantity, String description,
                                                        LocalDateTime createdAt) {
        IngredientMovement movement = new IngredientMovement(ingredient, order, type, reason,
                quantity, description, createdAt);
        ReflectionTestUtils.setField(movement, "id", id);
        return movement;
    }

    private IngredientMovementRequestDTO request(Long ingredientId, MovementType type,
                                                 IngredientMovementReason reason, Double quantity,
                                                 String description) {
        return new IngredientMovementRequestDTO(ingredientId, type, reason, quantity, description);
    }

    private Product buildProduct(Long id, boolean active) {
        Product product = new Product();
        ReflectionTestUtils.setField(product, "id", id);
        product.setName("Test product " + id);
        product.setActive(active);
        return product;
    }

    private ProductVariant buildVariant(Long id, boolean active, Product product, RecipeDetail... details) {
        ProductVariant variant = new ProductVariant();
        ReflectionTestUtils.setField(variant, "id", id);
        variant.setSize("Mediana");
        variant.setFlavor("Chocolate");
        variant.setActive(active);
        product.addVariant(variant);
        for (RecipeDetail detail : details) {
            variant.addRecipeDetail(detail);
        }
        return variant;
    }

    private RecipeDetail buildDetail(Long id, Ingredient ingredient, double quantity) {
        RecipeDetail detail = new RecipeDetail();
        ReflectionTestUtils.setField(detail, "id", id);
        detail.setIngredient(ingredient);
        detail.setQuantity(quantity);
        return detail;
    }

    private Ingredient buildIngredient(Long id, String name, UnitOfMeasure unit, Double stock) {
        Ingredient ingredient = new Ingredient();
        ReflectionTestUtils.setField(ingredient, "id", id);
        ingredient.setName(name);
        ingredient.setUnitOfMeasure(unit);
        ingredient.setStock(stock);
        ingredient.setActive(true);
        return ingredient;
    }
}
