package com.bluecake.service;

import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.IngredientMovement;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.IngredientMovementRepository;
import com.bluecake.repository.IngredientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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

    private IngredientMovementRequestDTO request(Long ingredientId, MovementType type,
                                                 IngredientMovementReason reason, Double quantity,
                                                 String description) {
        return new IngredientMovementRequestDTO(ingredientId, type, reason, quantity, description);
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
