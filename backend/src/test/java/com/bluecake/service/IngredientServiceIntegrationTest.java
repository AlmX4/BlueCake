package com.bluecake.service;

import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.ingredient.IngredientRequestDTO;
import com.bluecake.dto.ingredient.IngredientResponseDTO;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.ConflictException;
import com.bluecake.repository.IngredientRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class IngredientServiceIntegrationTest {

    @Autowired
    private IngredientService ingredientService;

    @Autowired
    private IngredientRepository ingredientRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<Long> createdIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long id : createdIds) {
            jdbcTemplate.update("DELETE FROM ingredients WHERE id = ?", id);
        }
        createdIds.clear();
    }

    @Test
    void updateAndStatusShouldPreserveConcurrentStockIncrease() {
        String name = "Test Concurrent Stock " + UUID.randomUUID();
        IngredientResponseDTO created = ingredientService.create(new IngredientRequestDTO(name, UnitOfMeasure.GRAM));
        createdIds.add(created.getId());

        jdbcTemplate.update("UPDATE ingredients SET stock = 5000 WHERE id = ?", created.getId());

        // Simulate a concurrent stock movement committing 5001 while status is toggled inside a transaction.
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        IngredientResponseDTO afterPatch = tx.execute(status -> {
            // Force reading the entity with stock = 5000 before the concurrent update.
            ingredientRepository.findById(created.getId()).orElseThrow();
            jdbcTemplate.update("UPDATE ingredients SET stock = 5001 WHERE id = ?", created.getId());
            return ingredientService.updateStatus(created.getId(), new ActiveStatusRequestDTO(false));
        });

        assertFalse(afterPatch.getActive());
        assertEquals(5001.0, jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, created.getId()));

        // Also verify PUT preserves a concurrent stock update (5002).
        String updatedName = name + " Edited";
        IngredientResponseDTO afterPut = tx.execute(status -> {
            ingredientRepository.findById(created.getId()).orElseThrow();
            jdbcTemplate.update("UPDATE ingredients SET stock = 5002 WHERE id = ?", created.getId());
            return ingredientService.update(created.getId(), new IngredientRequestDTO(updatedName, UnitOfMeasure.GRAM));
        });

        assertEquals(updatedName, afterPut.getName());
        assertEquals(5002.0, jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, created.getId()));
    }

    @Test
    void concurrentCreateWithSameNameShouldReturnConflictInsteadOf500() throws Exception {
        String sharedName = "Test Concurrent Name " + UUID.randomUUID();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<Boolean> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    IngredientResponseDTO dto = ingredientService.create(
                            new IngredientRequestDTO(sharedName, UnitOfMeasure.GRAM));
                    synchronized (createdIds) {
                        createdIds.add(dto.getId());
                    }
                    return true;
                } catch (ConflictException ex) {
                    return false;
                }
            });

            Future<Boolean> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    IngredientResponseDTO dto = ingredientService.create(
                            new IngredientRequestDTO(sharedName, UnitOfMeasure.GRAM));
                    synchronized (createdIds) {
                        createdIds.add(dto.getId());
                    }
                    return true;
                } catch (ConflictException ex) {
                    return false;
                }
            });

            ready.await();
            start.countDown();

            boolean firstSucceeded = first.get();
            boolean secondSucceeded = second.get();
            assertTrue(firstSucceeded ^ secondSucceeded,
                    "Exactly one concurrent request should succeed and the other should fail with ConflictException");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void updateToDuplicateNameShouldThrowConflictException() {
        String firstName = "Test First " + UUID.randomUUID();
        String secondName = "Test Second " + UUID.randomUUID();
        IngredientResponseDTO first = ingredientService.create(new IngredientRequestDTO(firstName, UnitOfMeasure.GRAM));
        IngredientResponseDTO second = ingredientService.create(new IngredientRequestDTO(secondName, UnitOfMeasure.GRAM));
        createdIds.add(first.getId());
        createdIds.add(second.getId());

        assertThrows(ConflictException.class,
                () -> ingredientService.update(second.getId(), new IngredientRequestDTO(firstName, UnitOfMeasure.GRAM)));
    }
}
