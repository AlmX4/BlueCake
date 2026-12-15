package com.bluecake.service;

import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.IngredientMovement;
import com.bluecake.entity.Order;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.RecipeDetail;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.IngredientMovementRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.ProductVariantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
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

    private Order buildOrder(Long id) {
        Order order = new Order();
        ReflectionTestUtils.setField(order, "id", id);
        return order;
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
