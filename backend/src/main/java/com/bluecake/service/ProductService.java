package com.bluecake.service;

import com.bluecake.dto.product.ProductDetailResponseDTO;
import com.bluecake.dto.product.ProductRequestDTO;
import com.bluecake.dto.product.ProductResponseDTO;
import com.bluecake.dto.product.ProductSummaryResponseDTO;
import com.bluecake.entity.Category;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.ProductRepository;
import com.bluecake.repository.ProductVariantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductVariantRepository variantRepository;
    private final InventoryService inventoryService;
    private final ProductVariantService productVariantService;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository,
                          ProductVariantRepository variantRepository, InventoryService inventoryService,
                          ProductVariantService productVariantService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.variantRepository = variantRepository;
        this.inventoryService = inventoryService;
        this.productVariantService = productVariantService;
    }

    @Transactional(readOnly = true)
    public List<ProductSummaryResponseDTO> listCatalog(Long categoryId, String name) {
        List<Product> products = productRepository.findCatalogProducts(categoryId, namePattern(name));
        if (products.isEmpty()) {
            return List.of();
        }

        List<Long> productIds = products.stream().map(Product::getId).toList();
        Map<Long, List<ProductVariant>> variantsByProduct = variantRepository
                .findAllByProductIdInAndActiveTrue(productIds).stream()
                .collect(Collectors.groupingBy(variant -> variant.getProduct().getId()));

        return products.stream()
                .map(product -> toSummary(product, variantsByProduct.getOrDefault(product.getId(), List.of())))
                .toList();
    }

    private String namePattern(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String text = name.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + text + "%";
    }

    private ProductSummaryResponseDTO toSummary(Product product, List<ProductVariant> activeVariants) {
        BigDecimal minPrice = activeVariants.stream().filter(inventoryService::hasValidRecipe)
                .map(ProductVariant::getPrice).min(BigDecimal::compareTo).orElse(null);
        boolean available = activeVariants.stream().anyMatch(
                variant -> inventoryService.calculateAvailableQuantity(variant) > 0);
        Category category = product.getCategory();
        return new ProductSummaryResponseDTO(product.getId(), product.getName(), category.getId(),
                category.getName(), product.getImageUrl(), minPrice, available);
    }

    @Transactional(readOnly = true)
    public ProductDetailResponseDTO getPublicDetail(Long id) {
        Product product = productRepository.findById(id)
                .filter(candidate -> Boolean.TRUE.equals(candidate.getActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        ProductResponseDTO details = toResponse(product);
        return new ProductDetailResponseDTO(details.id(), details.categoryId(), details.categoryName(), details.name(),
                details.description(), details.imageUrl(), details.active(), productVariantService.listActive(id));
    }

    @Transactional(readOnly = true)
    public List<ProductResponseDTO> list() {
        return productRepository.findAllByOrderByNameAscIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponseDTO get(Long id) {
        return toResponse(findProduct(id));
    }

    @Transactional
    public ProductResponseDTO create(ProductRequestDTO request) {
        String imageUrl = validateImageUrl(request.imageUrl());
        Category category = findCategoryForProduct(request.categoryId());

        Product product = new Product();
        product.setCategory(category);
        product.setName(request.name().strip());
        product.setDescription(request.description().strip());
        product.setImageUrl(imageUrl);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponseDTO update(Long id, ProductRequestDTO request) {
        String imageUrl = validateImageUrl(request.imageUrl());
        Category category = findCategoryForProduct(request.categoryId());

        productRepository.updateDetails(id, category, request.name().strip(), request.description().strip(), imageUrl);
        return toResponse(findProduct(id));
    }

    @Transactional
    public ProductResponseDTO updateStatus(Long id, Boolean active) {
        productRepository.updateActiveStatus(id, active);
        return toResponse(findProduct(id));
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    private Category findCategoryForProduct(Long id) {
        // Keep the selected category available until the product write commits.
        return categoryRepository.findByIdForProduct(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
    }

    private String validateImageUrl(String value) {
        String url = value.strip();
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Image URL must be a valid HTTP or HTTPS URL", ex);
        }
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getPort() > 65535) {
            throw new BadRequestException("Image URL must be a valid HTTP or HTTPS URL");
        }
        return url;
    }

    private ProductResponseDTO toResponse(Product product) {
        Category category = product.getCategory();
        return new ProductResponseDTO(product.getId(), category.getId(), category.getName(), product.getName(),
                product.getDescription(), product.getImageUrl(), product.getActive());
    }
}
