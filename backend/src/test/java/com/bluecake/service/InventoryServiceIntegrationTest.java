package com.bluecake.service;

import com.bluecake.dto.ingredient.IngredientRequestDTO;
import com.bluecake.dto.ingredient.IngredientResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class InventoryServiceIntegrationTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private IngredientService ingredientService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long id : createdIds) {
            jdbcTemplate.update("DELETE FROM ingredient_movements WHERE ingredient_id = ?", id);
            jdbcTemplate.update("DELETE FROM ingredients WHERE id = ?", id);
        }
        createdIds.clear();
    }

    @Test
    void manualMovementsShouldUpdateStockAndPersistImmutableHistory() {
        Long ingredientId = createIngredient("Test Inventory", UnitOfMeasure.GRAM);

        IngredientMovementResponseDTO first = inventoryService.registerManualMovement(
                movement(ingredientId, MovementType.IN, IngredientMovementReason.RESTOCK,
                        250.125, "  Compra de harina  "));

        assertEquals(250.125, stockOf(ingredientId));
        assertEquals(ingredientId, first.getIngredientId());
        assertEquals(nameOf(ingredientId), first.getIngredientName());
        assertEquals(UnitOfMeasure.GRAM, first.getUnitOfMeasure());
        assertNull(first.getOrderId());
        assertEquals(MovementType.IN, first.getType());
        assertEquals(IngredientMovementReason.RESTOCK, first.getReason());
        assertEquals(250.125, first.getQuantity());
        assertEquals("Compra de harina", first.getDescription());
        assertNotNull(first.getCreatedAt());

        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.OUT, IngredientMovementReason.WASTE, 50.125, "Pérdida"));
        assertEquals(200.0, stockOf(ingredientId));

        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.IN, IngredientMovementReason.ADJUSTMENT, 0.5, "Conteo"));
        assertEquals(200.5, stockOf(ingredientId));

        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.OUT, IngredientMovementReason.ADJUSTMENT, 0.5, "Conteo"));
        assertEquals(200.0, stockOf(ingredientId));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_id, type, reason, quantity, description FROM ingredient_movements "
                        + "WHERE ingredient_id = ? ORDER BY id",
                ingredientId);

        assertEquals(4, rows.size());
        for (Map<String, Object> row : rows) {
            assertNull(row.get("order_id"), "Manual movements must not be linked to an order");
        }
        assertEquals("IN", rows.get(0).get("type"));
        assertEquals("RESTOCK", rows.get(0).get("reason"));
        assertEquals(250.125, ((Number) rows.get(0).get("quantity")).doubleValue());
        assertEquals("Compra de harina", rows.get(0).get("description"));
    }

    @Test
    void outboundMovementBeyondStockShouldFailWithoutPersisting() {
        Long ingredientId = createIngredient("Test Conflict", UnitOfMeasure.GRAM);
        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.IN, IngredientMovementReason.RESTOCK, 10.0, "Carga inicial"));

        assertThrows(ConflictException.class, () -> inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.OUT, IngredientMovementReason.WASTE, 10.001, "Pérdida")));

        assertEquals(10.0, stockOf(ingredientId));
        assertEquals(1, movementCount(ingredientId));
    }

    @Test
    void unitIngredientShouldRejectFractionalQuantitiesAndAcceptWholeOnes() {
        Long ingredientId = createIngredient("Test Units", UnitOfMeasure.UNIT);

        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.IN, IngredientMovementReason.RESTOCK, 5.0, "Carga inicial"));

        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.OUT, IngredientMovementReason.WASTE, 1.5, "Media unidad")));
        assertEquals(5.0, stockOf(ingredientId));

        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.OUT, IngredientMovementReason.WASTE, 2.0, "Unidades dañadas"));
        assertEquals(3.0, stockOf(ingredientId));
        assertEquals(2, movementCount(ingredientId));
    }

    @Test
    void automaticOrderReasonsShouldBeRejectedWithoutTouchingStock() {
        Long ingredientId = createIngredient("Test Automatic", UnitOfMeasure.GRAM);

        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.OUT, IngredientMovementReason.ORDER_CONFIRMATION,
                1.0, "Pedido confirmado")));
        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.IN, IngredientMovementReason.ORDER_CANCELLATION,
                1.0, "Pedido cancelado")));

        assertEquals(0.0, stockOf(ingredientId));
        assertEquals(0, movementCount(ingredientId));
    }

    @Test
    void precisionLossWhenPersistingStockShouldNotCreateMovementOrChangeStock() {
        Long ingredientId = createIngredient("Test Precision", UnitOfMeasure.GRAM);
        jdbcTemplate.update("UPDATE ingredients SET stock = ? WHERE id = ?", 1.0E16, ingredientId);

        assertThrows(BadRequestException.class, () -> inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.IN, IngredientMovementReason.RESTOCK,
                1.0, "Entrada que perdería precisión")));

        assertEquals(1.0E16, stockOf(ingredientId));
        assertEquals(0, movementCount(ingredientId));
    }

    @Test
    void concurrentOutboundMovementsShouldSerializeAndNeverExceedStock() throws Exception {
        Long ingredientId = createIngredient("Test Concurrent Movement", UnitOfMeasure.GRAM);
        inventoryService.registerManualMovement(movement(
                ingredientId, MovementType.IN, IngredientMovementReason.RESTOCK, 100.0, "Carga inicial"));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> outboundMovement = () -> {
            start.await();
            try {
                inventoryService.registerManualMovement(movement(
                        ingredientId, MovementType.OUT, IngredientMovementReason.WASTE,
                        60.0, "Salida concurrente"));
                return true;
            } catch (ConflictException ex) {
                return false;
            }
        };

        try {
            Future<Boolean> first = executor.submit(outboundMovement);
            Future<Boolean> second = executor.submit(outboundMovement);
            start.countDown();

            boolean firstSucceeded = first.get(30, TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(30, TimeUnit.SECONDS);

            assertTrue(firstSucceeded ^ secondSucceeded,
                    "Exactly one concurrent outbound movement should succeed");
            assertEquals(40.0, stockOf(ingredientId));
            assertEquals(2, movementCount(ingredientId));
        } finally {
            executor.shutdownNow();
        }
    }

    private Long createIngredient(String prefix, UnitOfMeasure unit) {
        IngredientResponseDTO created = ingredientService.create(
                new IngredientRequestDTO(prefix + " " + UUID.randomUUID(), unit));
        createdIds.add(created.getId());
        return created.getId();
    }

    private IngredientMovementRequestDTO movement(Long ingredientId, MovementType type,
                                                  IngredientMovementReason reason, Double quantity,
                                                  String description) {
        return new IngredientMovementRequestDTO(ingredientId, type, reason, quantity, description);
    }

    private String nameOf(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT name FROM ingredients WHERE id = ?", String.class, ingredientId);
    }

    private Double stockOf(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, ingredientId);
    }

    private Integer movementCount(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ingredient_movements WHERE ingredient_id = ?",
                Integer.class, ingredientId);
    }
}
