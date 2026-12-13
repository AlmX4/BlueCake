package com.bluecake.service;

import com.bluecake.dto.ingredient.IngredientRequestDTO;
import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.dto.recipe.RecipeDetailResponseDTO;
import com.bluecake.dto.recipe.RecipeQuantityRequestDTO;
import com.bluecake.entity.Category;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class RecipeServiceIntegrationTest {

    @Autowired
    private RecipeService recipeService;

    @Autowired
    private IngredientService ingredientService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository productVariantRepository;

    @Autowired
    private IngredientRepository ingredientRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<Long> variantIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> ingredientIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long variantId : variantIds) {
            jdbcTemplate.update("DELETE FROM recipe_details WHERE product_variant_id = ?", variantId);
            jdbcTemplate.update("DELETE FROM product_variants WHERE id = ?", variantId);
        }
        for (Long productId : productIds) {
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        for (Long categoryId : categoryIds) {
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
        }
        for (Long ingredientId : ingredientIds) {
            jdbcTemplate.update("DELETE FROM ingredients WHERE id = ?", ingredientId);
        }
        variantIds.clear();
        productIds.clear();
        categoryIds.clear();
        ingredientIds.clear();
    }

    @Test
    void recipeLifecycleShouldPersistAndRemoveDetailsWithoutChangingStock() {
        ProductVariant variant = createVariant();
        Ingredient ingredient = createIngredient(UnitOfMeasure.GRAM);

        assertTrue(recipeService.getByVariant(variant.getId()).ingredients().isEmpty());

        RecipeDetailResponseDTO created = recipeService.addIngredient(
                variant.getId(), new RecipeDetailRequestDTO(ingredient.getId(), 125.5));

        assertNotNull(created.id());
        assertEquals(ingredient.getId(), created.ingredientId());
        assertEquals(125.5, created.quantity());
        assertEquals(1, recipeService.getByVariant(variant.getId()).ingredients().size());
        assertEquals(1, recipeDetailCount(variant.getId()));
        assertEquals(1000.0, stockOf(ingredient.getId()));

        RecipeDetailResponseDTO updated = recipeService.updateQuantity(
                created.id(), new RecipeQuantityRequestDTO(250.75));
        assertEquals(250.75, updated.quantity());
        assertEquals(1000.0, stockOf(ingredient.getId()));

        recipeService.remove(updated.id());

        assertTrue(recipeService.getByVariant(variant.getId()).ingredients().isEmpty());
        assertEquals(0, recipeDetailCount(variant.getId()));
        assertEquals(1000.0, stockOf(ingredient.getId()));
    }

    @Test
    void unitIngredientShouldRejectFractionalQuantityAndAcceptWholeOne() {
        ProductVariant variant = createVariant();
        Ingredient ingredient = createIngredient(UnitOfMeasure.UNIT);

        assertThrows(BadRequestException.class, () -> recipeService.addIngredient(
                variant.getId(), new RecipeDetailRequestDTO(ingredient.getId(), 2.5)));
        assertTrue(recipeService.getByVariant(variant.getId()).ingredients().isEmpty());

        RecipeDetailResponseDTO created = recipeService.addIngredient(
                variant.getId(), new RecipeDetailRequestDTO(ingredient.getId(), 3.0));

        assertEquals(3.0, created.quantity());
        assertEquals(1, recipeDetailCount(variant.getId()));
        assertEquals(1000.0, stockOf(ingredient.getId()));
    }

    @Test
    void duplicateIngredientShouldBeRejectedWithoutInsertingAnotherRow() {
        ProductVariant variant = createVariant();
        Ingredient ingredient = createIngredient(UnitOfMeasure.GRAM);

        recipeService.addIngredient(variant.getId(),
                new RecipeDetailRequestDTO(ingredient.getId(), 125.5));

        assertThrows(ConflictException.class, () -> recipeService.addIngredient(
                variant.getId(), new RecipeDetailRequestDTO(ingredient.getId(), 200.0)));

        assertEquals(1, recipeDetailCount(variant.getId()));
        assertEquals(1000.0, stockOf(ingredient.getId()));
    }

    @Test
    void missingVariantOrIngredientShouldThrowNotFound() {
        ProductVariant variant = createVariant();
        Ingredient ingredient = createIngredient(UnitOfMeasure.GRAM);

        assertThrows(ResourceNotFoundException.class,
                () -> recipeService.getByVariant(9_000_000_000L));
        assertThrows(ResourceNotFoundException.class, () -> recipeService.addIngredient(
                variant.getId(), new RecipeDetailRequestDTO(9_000_000_000L, 10.0)));

        assertEquals(0, recipeDetailCount(variant.getId()));
        assertEquals(1000.0, stockOf(ingredient.getId()));
    }

    @Test
    void concurrentUnitChangeToUnitShouldMakeFractionalRecipePostFailWithoutPersisting() throws Exception {
        ProductVariant variant = createVariant();
        Ingredient ingredient = createIngredient(UnitOfMeasure.GRAM);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ingredientLocked = new CountDownLatch(1);
        CountDownLatch allowUnitChangeCommit = new CountDownLatch(1);
        CountDownLatch recipeCallStarted = new CountDownLatch(1);
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try {
            Future<?> unitChange = executor.submit(() -> transactionTemplate.execute(status -> {
                ingredientRepository.findByIdForUpdate(ingredient.getId()).orElseThrow();
                ingredientLocked.countDown();
                awaitLatch(allowUnitChangeCommit);
                ingredientService.update(ingredient.getId(),
                        new IngredientRequestDTO(ingredient.getName(), UnitOfMeasure.UNIT));
                return null;
            }));

            assertTrue(ingredientLocked.await(10, TimeUnit.SECONDS),
                    "Unit change transaction should lock the ingredient");

            Future<Boolean> recipeAttempt = executor.submit(() -> {
                recipeCallStarted.countDown();
                try {
                    recipeService.addIngredient(variant.getId(),
                            new RecipeDetailRequestDTO(ingredient.getId(), 0.5));
                    return false;
                } catch (BadRequestException ex) {
                    return true;
                }
            });

            assertTrue(recipeCallStarted.await(10, TimeUnit.SECONDS),
                    "Recipe transaction should start");
            Thread.sleep(300);
            assertFalse(recipeAttempt.isDone(),
                    "Recipe add should wait while the ingredient row is locked");

            allowUnitChangeCommit.countDown();
            unitChange.get(10, TimeUnit.SECONDS);

            assertTrue(recipeAttempt.get(10, TimeUnit.SECONDS),
                    "Recipe add should reject a fractional UNIT quantity after the unit change commits");
            assertEquals("UNIT", jdbcTemplate.queryForObject(
                    "SELECT unit_of_measure FROM ingredients WHERE id = ?",
                    String.class, ingredient.getId()));
            assertEquals(0, recipeDetailCount(variant.getId()));
            assertEquals(1000.0, stockOf(ingredient.getId()));
        } finally {
            allowUnitChangeCommit.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for latch");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for latch", ex);
        }
    }

    private ProductVariant createVariant() {
        String suffix = UUID.randomUUID().toString();

        Category category = new Category();
        category.setName("Test Recipe Category " + suffix);
        category.setDescription("Integration test category");
        categoryRepository.saveAndFlush(category);
        categoryIds.add(category.getId());

        Product product = new Product();
        product.setCategory(category);
        product.setName("Test Recipe Product " + suffix);
        product.setDescription("Integration test product");
        product.setImageUrl("https://example.com/cake.png");
        product.setActive(true);
        productRepository.saveAndFlush(product);
        productIds.add(product.getId());

        ProductVariant variant = new ProductVariant();
        variant.setSize("Mediana");
        variant.setFlavor("Chocolate");
        variant.setPrice(BigDecimal.valueOf(50_000));
        variant.setFinishedStock(0);
        variant.setActive(true);
        product.addVariant(variant);
        productVariantRepository.saveAndFlush(variant);
        variantIds.add(variant.getId());

        return variant;
    }

    private Ingredient createIngredient(UnitOfMeasure unitOfMeasure) {
        Ingredient ingredient = new Ingredient();
        ingredient.setName("Test Recipe Ingredient " + UUID.randomUUID());
        ingredient.setUnitOfMeasure(unitOfMeasure);
        ingredient.setStock(1000.0);
        ingredient.setActive(true);
        ingredientRepository.saveAndFlush(ingredient);
        ingredientIds.add(ingredient.getId());
        return ingredient;
    }

    private Double stockOf(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, ingredientId);
    }

    private Integer recipeDetailCount(Long variantId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM recipe_details WHERE product_variant_id = ?",
                Integer.class, variantId);
    }
}
