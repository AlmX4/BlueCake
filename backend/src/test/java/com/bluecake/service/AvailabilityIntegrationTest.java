package com.bluecake.service;

import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.entity.Category;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.ConflictException;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.IngredientRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class AvailabilityIntegrationTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private RecipeService recipeService;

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
    void individualAvailabilityShouldUseTheLimitingIngredientAndKeepStock() {
        Product product = createProduct();
        ProductVariant variant = createVariant(product);
        Ingredient flour = createIngredient(UnitOfMeasure.GRAM, 100.0);
        Ingredient sugar = createIngredient(UnitOfMeasure.GRAM, 100.0);

        recipeService.addIngredient(variant.getId(),
                new RecipeDetailRequestDTO(flour.getId(), 30.0));
        recipeService.addIngredient(variant.getId(),
                new RecipeDetailRequestDTO(sugar.getId(), 40.0));

        assertEquals(2, inventoryService.calculateAvailableQuantity(variant.getId()));
        assertEquals(100.0, stockOf(flour.getId()));
        assertEquals(100.0, stockOf(sugar.getId()));
    }

    @Test
    void emptyRecipeShouldHaveZeroAvailability() {
        Product product = createProduct();
        ProductVariant variant = createVariant(product);

        assertEquals(0, inventoryService.calculateAvailableQuantity(variant.getId()));
    }

    @Test
    void sharedIngredientConsumptionShouldAccumulateAndRejectExcess() {
        Product product = createProduct();
        ProductVariant first = createVariant(product);
        ProductVariant second = createVariant(product);
        Ingredient shared = createIngredient(UnitOfMeasure.GRAM, 10.0);

        recipeService.addIngredient(first.getId(),
                new RecipeDetailRequestDTO(shared.getId(), 2.0));
        recipeService.addIngredient(second.getId(),
                new RecipeDetailRequestDTO(shared.getId(), 3.0));

        // 2 x 2 + 1 x 3 = 7 <= 10.
        inventoryService.validateAvailability(Map.of(first.getId(), 2, second.getId(), 1));

        // 2 x 2 + 2 x 3 = 10, exact stock.
        inventoryService.validateAvailability(Map.of(first.getId(), 2, second.getId(), 2));

        // 2 x 2 + 3 x 3 = 13 > 10.
        assertThrows(ConflictException.class, () -> inventoryService.validateAvailability(
                Map.of(first.getId(), 2, second.getId(), 3)));

        assertEquals(10.0, stockOf(shared.getId()));
    }

    @Test
    void inactiveIngredientShouldMakeRecipeUnavailable() {
        Product product = createProduct();
        ProductVariant variant = createVariant(product);
        Ingredient ingredient = createIngredient(UnitOfMeasure.GRAM, 10.0);
        ingredient.setActive(false);
        ingredientRepository.saveAndFlush(ingredient);
        recipeService.addIngredient(variant.getId(),
                new RecipeDetailRequestDTO(ingredient.getId(), 2.0));

        assertEquals(0, inventoryService.calculateAvailableQuantity(variant.getId()));
    }

    private Product createProduct() {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setName("Availability Category " + suffix);
        category.setDescription("Availability integration test category");
        categoryRepository.saveAndFlush(category);
        categoryIds.add(category.getId());

        Product product = new Product();
        product.setCategory(category);
        product.setName("Availability Product " + suffix);
        product.setDescription("Availability integration test product");
        product.setImageUrl("https://example.com/cake.png");
        product.setActive(true);
        productRepository.saveAndFlush(product);
        productIds.add(product.getId());
        return product;
    }

    private ProductVariant createVariant(Product product) {
        ProductVariant variant = new ProductVariant();
        variant.setSize("Mediana " + UUID.randomUUID());
        variant.setFlavor("Chocolate");
        variant.setPrice(BigDecimal.valueOf(50_000));
        variant.setFinishedStock(0);
        variant.setActive(true);
        product.addVariant(variant);
        productVariantRepository.saveAndFlush(variant);
        variantIds.add(variant.getId());
        return variant;
    }

    private Ingredient createIngredient(UnitOfMeasure unitOfMeasure, double stock) {
        Ingredient ingredient = new Ingredient();
        ingredient.setName("Availability Ingredient " + UUID.randomUUID());
        ingredient.setUnitOfMeasure(unitOfMeasure);
        ingredient.setStock(stock);
        ingredient.setActive(true);
        ingredientRepository.saveAndFlush(ingredient);
        ingredientIds.add(ingredient.getId());
        return ingredient;
    }

    private Double stockOf(Long ingredientId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM ingredients WHERE id = ?", Double.class, ingredientId);
    }
}
