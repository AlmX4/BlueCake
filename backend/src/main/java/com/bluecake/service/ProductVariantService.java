package com.bluecake.service;

import com.bluecake.dto.product.VariantRequestDTO;
import com.bluecake.dto.product.VariantResponseDTO;
import com.bluecake.entity.Ingredient;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.RecipeDetail;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class ProductVariantService {

    private static final BigDecimal MAX_AVAILABLE = BigDecimal.valueOf(Integer.MAX_VALUE);
    private static final String DUPLICATE_VARIANT = "This size and flavor already exist for the product";

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;

    public ProductVariantService(ProductRepository productRepository, ProductVariantRepository variantRepository) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
    }

    @Transactional(readOnly = true)
    public List<VariantResponseDTO> list(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found");
        }
        return variantRepository.findAllByProductIdOrderByIdAsc(productId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public VariantResponseDTO create(Long productId, VariantRequestDTO request) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        ProductVariant variant = new ProductVariant();
        variant.setSize(request.size().strip());
        variant.setFlavor(request.flavor().strip());
        variant.setPrice(request.price().setScale(2));
        product.addVariant(variant);
        try {
            variantRepository.saveAndFlush(variant);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(DUPLICATE_VARIANT, ex);
        }
        return toResponse(variant);
    }

    @Transactional
    public VariantResponseDTO update(Long id, VariantRequestDTO request) {
        try {
            variantRepository.updateDetails(id, request.size().strip(), request.flavor().strip(),
                    request.price().setScale(2));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(DUPLICATE_VARIANT, ex);
        }
        return toResponse(findVariant(id));
    }

    @Transactional
    public VariantResponseDTO updateStatus(Long id, Boolean active) {
        variantRepository.updateActiveStatus(id, active);
        return toResponse(findVariant(id));
    }

    private ProductVariant findVariant(Long id) {
        return variantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));
    }

    private VariantResponseDTO toResponse(ProductVariant variant) {
        int quantity = availableQuantity(variant);
        return new VariantResponseDTO(variant.getId(), variant.getProduct().getId(), variant.getSize(),
                variant.getFlavor(), variant.getPrice(), variant.getActive(), quantity > 0, quantity);
    }

    private int availableQuantity(ProductVariant variant) {
        if (!Boolean.TRUE.equals(variant.getActive()) || !Boolean.TRUE.equals(variant.getProduct().getActive())) {
            return 0;
        }

        List<RecipeDetail> details = variant.getRecipeDetails();
        if (details.isEmpty()) {
            return 0;
        }

        // The ingredient with the lowest capacity determines the number of portions.
        BigDecimal capacity = MAX_AVAILABLE;
        for (RecipeDetail detail : details) {
            Ingredient ingredient = detail.getIngredient();
            if (!Boolean.TRUE.equals(ingredient.getActive()) || !isNonNegative(ingredient.getStock())
                    || !isNonNegative(detail.getQuantity())) {
                return 0;
            }

            BigDecimal stock = normalize(ingredient.getStock());
            BigDecimal needed = normalize(detail.getQuantity());
            if (needed.signum() <= 0 || (ingredient.getUnitOfMeasure() == UnitOfMeasure.UNIT
                    && (stock.stripTrailingZeros().scale() > 0 || needed.stripTrailingZeros().scale() > 0))) {
                return 0;
            }
            capacity = capacity.min(stock.divide(needed, 0, RoundingMode.DOWN));
        }
        return capacity.intValueExact();
    }

    private boolean isNonNegative(Double value) {
        return value != null && Double.isFinite(value) && value >= 0;
    }

    private BigDecimal normalize(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
    }
}
