package com.bluecake.service;

import com.bluecake.dto.category.CategoryRequestDTO;
import com.bluecake.dto.category.CategoryResponseDTO;
import com.bluecake.entity.Category;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.CategoryRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponseDTO> list() {
        return categoryRepository.findAll(Sort.by("name")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponseDTO get(Long id) {
        return toResponse(findCategory(id));
    }

    @Transactional
    public CategoryResponseDTO create(CategoryRequestDTO request) {
        return save(new Category(), request);
    }

    @Transactional
    public CategoryResponseDTO update(Long id, CategoryRequestDTO request) {
        return save(findCategory(id), request);
    }

    @Transactional
    public void delete(Long id) {
        try {
            // The foreign key rejects deletion even if a product was just assigned to this category.
            if (categoryRepository.deleteCategory(id) == 0) {
                throw new ResourceNotFoundException("Category not found");
            }
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Category has associated products", ex);
        }
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
    }

    private CategoryResponseDTO save(Category category, CategoryRequestDTO request) {
        category.setName(request.name().strip());
        category.setDescription(request.description());
        try {
            return toResponse(categoryRepository.saveAndFlush(category));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Category name is already in use", ex);
        }
    }

    private CategoryResponseDTO toResponse(Category category) {
        return new CategoryResponseDTO(category.getId(), category.getName(), category.getDescription());
    }
}
