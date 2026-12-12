package com.bluecake.service;

import com.bluecake.dto.product.ProductRequestDTO;
import com.bluecake.dto.product.ProductResponseDTO;
import com.bluecake.entity.Category;
import com.bluecake.entity.Product;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CategoryRepository;
import com.bluecake.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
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
