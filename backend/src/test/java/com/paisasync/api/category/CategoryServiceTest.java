package com.paisasync.api.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CategoryServiceTest {

    private CategoryRepository categoryRepository;
    private CurrentUserProvider currentUserProvider;
    private CategoryService categoryService;
    private UUID userId;

    @BeforeEach
    void setUp() {
        categoryRepository = mock(CategoryRepository.class);
        currentUserProvider = mock(CurrentUserProvider.class);
        userId = CurrentUserProvider.DEV_USER_ID;
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        categoryService = new CategoryService(categoryRepository, currentUserProvider);
    }

    @Test
    void createCategoryAppliesDefaultsAndValidatesStyling() {
        when(categoryRepository.existsDuplicateForUserOrBuiltIn(userId, CategoryType.expense, "pet care", null))
                .thenReturn(false);
        when(categoryRepository.saveAndFlush(any(CategoryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse created = categoryService.createCategory(
                new CreateCategoryRequest("  Pet Care ", CategoryType.expense, null, null)
        );
        assertThat(created.name()).isEqualTo("Pet Care");
        assertThat(created.iconKey()).isEqualTo("banknote");
        assertThat(created.accentClass()).isEqualTo("bg-accent/10 text-accent");
        assertThat(created.isBuiltIn()).isFalse();
        assertThat(created.isArchived()).isFalse();

        assertThatThrownBy(() -> categoryService.createCategory(
                new CreateCategoryRequest("Pet Care", CategoryType.expense, "not_a_real_icon", null)
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(de.getCode()).isEqualTo("invalid-category-icon");
                });

        assertThatThrownBy(() -> categoryService.createCategory(
                new CreateCategoryRequest("Pet Care", CategoryType.expense, "utensils", "bg-red-500 text-white")
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(de.getCode()).isEqualTo("invalid-category-accent");
                });
    }

    @Test
    void builtInCategoryCannotBeRenamedArchivedRestoredOrDeleted() {
        UUID builtInId = UUID.fromString("10000000-0000-0000-0000-000000000004");
        CategoryEntity builtIn = new CategoryEntity(
                builtInId,
                null,
                "food_dining",
                "Food & Dining",
                "food & dining",
                CategoryType.expense,
                true,
                false,
                "utensils",
                "bg-accent/10 text-accent"
        );
        when(categoryRepository.findVisibleById(builtInId, userId)).thenReturn(Optional.of(builtIn));

        assertThatThrownBy(() -> categoryService.renameCategory(builtInId, new RenameCategoryRequest("Dining")))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("built-in-category-immutable"));

        assertThatThrownBy(() -> categoryService.archiveCategory(builtInId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("built-in-category-immutable"));

        assertThatThrownBy(() -> categoryService.restoreCategory(builtInId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("built-in-category-immutable"));

        assertThatThrownBy(() -> categoryService.deleteCategory(builtInId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("built-in-category-immutable"));
    }

    @Test
    void usedCustomCategoryCannotBeDeletedAndMustBeArchivedInstead() {
        UUID customId = UUID.randomUUID();
        CategoryEntity custom = new CategoryEntity(
                customId,
                userId,
                null,
                "Coffee",
                "coffee",
                CategoryType.expense,
                false,
                false,
                "utensils",
                "bg-accent/10 text-accent"
        );
        when(categoryRepository.findVisibleById(customId, userId)).thenReturn(Optional.of(custom));
        when(categoryRepository.countUsageFlag(userId.toString(), customId.toString())).thenReturn(1);

        assertThatThrownBy(() -> categoryService.deleteCategory(customId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("category-in-use");
                });

        when(categoryRepository.saveAndFlush(any(CategoryEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        CategoryResponse archived = categoryService.archiveCategory(customId);
        assertThat(archived.isArchived()).isTrue();
        verify(categoryRepository).saveAndFlush(custom);
    }
}
