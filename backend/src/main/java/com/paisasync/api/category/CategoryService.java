package com.paisasync.api.category;

import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Domain service for managing built-in and custom categories. */
@Service
public class CategoryService {

    private static final int MAX_NAME_LENGTH = 40;

    private final CategoryRepository categoryRepository;
    private final CurrentUserProvider currentUserProvider;

    public CategoryService(CategoryRepository categoryRepository, CurrentUserProvider currentUserProvider) {
        this.categoryRepository = categoryRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(CategoryType type, boolean includeArchived) {
        UUID userId = currentUserProvider.getCurrentUserId();
        List<CategoryEntity> categories = categoryRepository.findVisibleCategories(userId, type, includeArchived);
        Set<UUID> usedCategoryIds = categoryRepository.findUsedCategoryIdsByUserId(userId.toString()).stream()
                .map(UUID::fromString)
                .collect(Collectors.toSet());

        return categories.stream()
                .map(cat -> toResponse(cat, usedCategoryIds.contains(cat.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse getCategory(UUID categoryId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        CategoryEntity category = findVisibleCategory(categoryId, userId);
        boolean inUse = isCategoryInUse(userId, category.getId());
        return toResponse(category, inUse);
    }

    @Transactional
    public CategoryResponse createCategory(CreateCategoryRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        String trimmedName = normalizeAndValidateName(request.name());
        String normalizedName = normalizeForComparison(trimmedName);

        if (categoryRepository.existsDuplicateForUserOrBuiltIn(userId, request.type(), normalizedName, null)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "category-already-exists",
                    "A " + request.type() + " category with this name already exists"
            );
        }

        String iconKey = resolveIconKey(request.iconKey(), request.type());
        String accentClass = resolveAccentClass(request.accentClass(), request.type());

        CategoryEntity entity = new CategoryEntity(
                UUID.randomUUID(),
                userId,
                null,
                trimmedName,
                normalizedName,
                request.type(),
                false,
                false,
                iconKey,
                accentClass
        );
        CategoryEntity saved = categoryRepository.saveAndFlush(entity);
        return toResponse(saved, false);
    }

    @Transactional
    public CategoryResponse renameCategory(UUID categoryId, RenameCategoryRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        CategoryEntity category = findMutableCustomCategory(categoryId, userId);

        String trimmedName = normalizeAndValidateName(request.name());
        String normalizedName = normalizeForComparison(trimmedName);

        if (categoryRepository.existsDuplicateForUserOrBuiltIn(userId, category.getType(), normalizedName, categoryId)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "category-already-exists",
                    "A " + category.getType() + " category with this name already exists"
            );
        }

        category.rename(trimmedName, normalizedName);
        CategoryEntity saved = categoryRepository.saveAndFlush(category);
        return toResponse(saved, isCategoryInUse(userId, saved.getId()));
    }

    @Transactional
    public CategoryResponse archiveCategory(UUID categoryId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        CategoryEntity category = findMutableCustomCategory(categoryId, userId);

        category.setArchived(true);
        CategoryEntity saved = categoryRepository.saveAndFlush(category);
        return toResponse(saved, isCategoryInUse(userId, saved.getId()));
    }

    @Transactional
    public CategoryResponse restoreCategory(UUID categoryId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        CategoryEntity category = findMutableCustomCategory(categoryId, userId);

        category.setArchived(false);
        CategoryEntity saved = categoryRepository.saveAndFlush(category);
        return toResponse(saved, isCategoryInUse(userId, saved.getId()));
    }

    @Transactional
    public void deleteCategory(UUID categoryId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        CategoryEntity category = findMutableCustomCategory(categoryId, userId);

        if (isCategoryInUse(userId, categoryId)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "category-in-use",
                    "Used categories cannot be deleted — archive instead"
            );
        }

        categoryRepository.delete(category);
        categoryRepository.flush();
    }

    private CategoryEntity findVisibleCategory(UUID categoryId, UUID userId) {
        return categoryRepository.findVisibleById(categoryId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "category-not-found",
                        "Category not found"
                ));
    }

    private CategoryEntity findMutableCustomCategory(UUID categoryId, UUID userId) {
        CategoryEntity category = findVisibleCategory(categoryId, userId);
        if (category.isBuiltIn()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "built-in-category-immutable",
                    "Built-in categories cannot be modified or deleted"
            );
        }
        return category;
    }

    private boolean isCategoryInUse(UUID userId, UUID categoryId) {
        return categoryRepository.countUsageFlag(userId.toString(), categoryId.toString()) > 0;
    }

    private static String normalizeAndValidateName(String rawName) {
        String trimmed = rawName == null ? "" : rawName.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-category-name",
                    "Category name must be between 1 and 40 characters"
            );
        }
        return trimmed;
    }

    private static String normalizeForComparison(String trimmedName) {
        return trimmedName.toLowerCase(Locale.ROOT);
    }

    private static String resolveIconKey(String rawIconKey, CategoryType type) {
        if (rawIconKey == null) {
            return CategoryStyling.defaultIconKey(type);
        }
        String trimmed = rawIconKey.trim();
        if (!CategoryStyling.VALID_ICON_KEYS.contains(trimmed)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-category-icon",
                    "Unsupported category iconKey: " + rawIconKey
            );
        }
        return trimmed;
    }

    private static String resolveAccentClass(String rawAccentClass, CategoryType type) {
        if (rawAccentClass == null) {
            return CategoryStyling.defaultAccentClass(type);
        }
        String trimmed = rawAccentClass.trim();
        if (!CategoryStyling.VALID_ACCENT_CLASSES.contains(trimmed)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-category-accent",
                    "Unsupported category accentClass: " + rawAccentClass
            );
        }
        return trimmed;
    }

    private static CategoryResponse toResponse(CategoryEntity category, boolean inUse) {
        return new CategoryResponse(
                category.getId(),
                category.getCode(),
                category.getName(),
                category.getType(),
                category.isBuiltIn(),
                category.isArchived(),
                category.getIconKey(),
                category.getAccentClass(),
                inUse
        );
    }
}
