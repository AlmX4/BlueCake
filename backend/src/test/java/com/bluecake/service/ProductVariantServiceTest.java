package com.bluecake.service;

import com.bluecake.dto.product.VariantResponseDTO;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductVariantServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductVariantRepository variantRepository;

    @Mock
    private InventoryService inventoryService;

    @InjectMocks
    private ProductVariantService productVariantService;

    @Test
    void listShouldExposeAvailabilityCalculatedByInventoryService() {
        Product product = buildProduct(10L);
        ProductVariant variant = buildVariant(1L, product);
        when(productRepository.existsById(10L)).thenReturn(true);
        when(variantRepository.findAllByProductIdOrderByIdAsc(10L)).thenReturn(List.of(variant));
        when(inventoryService.calculateAvailableQuantity(variant)).thenReturn(3);

        VariantResponseDTO response = productVariantService.list(10L).get(0);

        assertEquals(1L, response.id());
        assertEquals(10L, response.productId());
        assertEquals(Boolean.TRUE, response.available());
        assertEquals(3, response.availableQuantity());
    }

    private Product buildProduct(Long id) {
        Product product = new Product();
        ReflectionTestUtils.setField(product, "id", id);
        product.setName("Test product");
        product.setActive(true);
        return product;
    }

    private ProductVariant buildVariant(Long id, Product product) {
        ProductVariant variant = new ProductVariant();
        ReflectionTestUtils.setField(variant, "id", id);
        variant.setSize("Mediana");
        variant.setFlavor("Chocolate");
        variant.setPrice(BigDecimal.valueOf(50_000));
        variant.setActive(true);
        product.addVariant(variant);
        return variant;
    }
}
