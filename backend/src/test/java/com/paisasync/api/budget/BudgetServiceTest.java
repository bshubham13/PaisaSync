package com.paisasync.api.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BudgetServiceTest {

    private BudgetRepository budgetRepository;
    private CategoryRepository categoryRepository;
    private BudgetService budgetService;

    private UUID userId;
    private UUID expenseCatId;
    private UUID incomeCatId;
    private UUID archivedCatId;

    @BeforeEach
    void setUp() {
        budgetRepository = mock(BudgetRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);

        userId = CurrentUserProvider.DEV_USER_ID;
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        when(budgetRepository.saveAndFlush(any(BudgetEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(budgetRepository.summarizeExpensesByMonthAndCategory(any(), any())).thenReturn(List.of());

        expenseCatId = UUID.randomUUID();
        incomeCatId = UUID.randomUUID();
        archivedCatId = UUID.randomUUID();

        when(categoryRepository.findVisibleById(expenseCatId, userId))
                .thenReturn(Optional.of(new CategoryEntity(
                        expenseCatId, null, "food", "Food", "food", CategoryType.expense, true, false, "utensils", "bg-accent/10 text-accent"
                )));
        when(categoryRepository.findVisibleById(incomeCatId, userId))
                .thenReturn(Optional.of(new CategoryEntity(
                        incomeCatId, null, "salary", "Salary", "salary", CategoryType.income, true, false, "briefcase", "bg-pos/10 text-pos"
                )));
        when(categoryRepository.findVisibleById(archivedCatId, userId))
                .thenReturn(Optional.of(new CategoryEntity(
                        archivedCatId, userId, null, "Old", "old", CategoryType.expense, false, true, "banknote", "bg-accent/10 text-accent"
                )));

        budgetService = new BudgetService(budgetRepository, categoryRepository, currentUserProvider);
    }

    @Test
    void computesOverflowSafeBudgetStatuses() {
        assertThat(BudgetService.computeStatus(79, 100)).isEqualTo(BudgetStatus.on_track);
        assertThat(BudgetService.computeStatus(80, 100)).isEqualTo(BudgetStatus.warning);
        assertThat(BudgetService.computeStatus(100, 100)).isEqualTo(BudgetStatus.warning);
        assertThat(BudgetService.computeStatus(101, 100)).isEqualTo(BudgetStatus.exceeded);

        long hugeLimit = (Long.MAX_VALUE / 20) * 10;
        long eightyPercent = (hugeLimit / 10) * 8;
        assertThat(BudgetService.computeStatus(eightyPercent - 1, hugeLimit)).isEqualTo(BudgetStatus.on_track);
        assertThat(BudgetService.computeStatus(eightyPercent, hugeLimit)).isEqualTo(BudgetStatus.warning);
        assertThat(BudgetService.computeStatus(hugeLimit, hugeLimit)).isEqualTo(BudgetStatus.warning);
        assertThat(BudgetService.computeStatus(hugeLimit + 1, hugeLimit)).isEqualTo(BudgetStatus.exceeded);
    }

    @Test
    void rejectsIncomeCategoryDuplicateBudgetAndInvalidMonth() {
        assertThatThrownBy(() -> budgetService.createBudget(new BudgetRequest("2026-12", incomeCatId, 50_000L)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("category-type-mismatch"));

        when(budgetRepository.existsByUserIdAndMonthKeyAndCategoryId(userId, "2026-12", expenseCatId)).thenReturn(true);
        assertThatThrownBy(() -> budgetService.createBudget(new BudgetRequest("2026-12", expenseCatId, 50_000L)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("budget-already-exists");
                });

        assertThatThrownBy(() -> budgetService.listBudgets("2026-13"))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("invalid-month-key"));
    }

    @Test
    void archivedCategoryRejectedOnCreateButPreservedOnUpdate() {
        assertThatThrownBy(() -> budgetService.createBudget(new BudgetRequest("2026-12", archivedCatId, 20_000L)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("category-archived");
                });

        UUID budgetId = UUID.randomUUID();
        BudgetEntity existing = new BudgetEntity(budgetId, userId, "2026-12", archivedCatId, 20_000L);
        when(budgetRepository.findByIdAndUserId(budgetId, userId)).thenReturn(Optional.of(existing));

        BudgetProgressResponse updated = budgetService.updateBudget(
                budgetId, new BudgetRequest("2026-12", archivedCatId, 30_000L)
        );
        assertThat(updated.limitPaise()).isEqualTo(30_000L);
        assertThat(updated.categoryId()).isEqualTo(archivedCatId);
    }
}
