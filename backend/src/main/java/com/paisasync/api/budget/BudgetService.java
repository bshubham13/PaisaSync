package com.paisasync.api.budget;

import com.paisasync.api.budget.BudgetRepository.ExpenseAggregateProjection;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Domain service for managing monthly expense category budgets and derived spending progress. */
@Service
public class BudgetService {

    private static final Pattern MONTH_KEY_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final BigInteger ONE_HUNDRED = BigInteger.valueOf(100);
    private static final BigInteger EIGHTY = BigInteger.valueOf(80);

    private final BudgetRepository budgetRepository;
    private final CategoryRepository categoryRepository;
    private final CurrentUserProvider currentUserProvider;

    public BudgetService(
            BudgetRepository budgetRepository,
            CategoryRepository categoryRepository,
            CurrentUserProvider currentUserProvider
    ) {
        this.budgetRepository = budgetRepository;
        this.categoryRepository = categoryRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public BudgetListResponse listBudgets(String month) {
        String normalizedMonth = normalizeOptionalMonth(month);
        UUID userId = currentUserProvider.getCurrentUserId();

        List<BudgetEntity> budgets = normalizedMonth != null
                ? budgetRepository.findAllByUserIdAndMonthKeyOrderByCategoryIdAsc(userId, normalizedMonth)
                : budgetRepository.findAllByUserIdOrderByMonthKeyDescCategoryIdAsc(userId);

        Map<ExpenseKey, ExpenseTotals> expenseMap = loadExpenseMap(userId, normalizedMonth);
        List<BudgetProgressResponse> items = budgets.stream()
                .map(b -> toProgressResponse(
                        b,
                        expenseMap.getOrDefault(new ExpenseKey(b.getMonthKey(), b.getCategoryId()), ExpenseTotals.EMPTY)
                ))
                .toList();

        return new BudgetListResponse(items, summarize(items));
    }

    @Transactional(readOnly = true)
    public BudgetProgressResponse getBudget(UUID budgetId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        BudgetEntity budget = findOwnedBudget(budgetId, userId);
        Map<ExpenseKey, ExpenseTotals> expenseMap = loadExpenseMap(userId, budget.getMonthKey());
        ExpenseTotals totals = expenseMap.getOrDefault(
                new ExpenseKey(budget.getMonthKey(), budget.getCategoryId()),
                ExpenseTotals.EMPTY
        );
        return toProgressResponse(budget, totals);
    }

    @Transactional
    public BudgetProgressResponse createBudget(BudgetRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        String monthKey = validateRequiredMonth(request.month());
        CategoryEntity category = validateExpenseCategory(request.categoryId(), userId, null);

        if (budgetRepository.existsByUserIdAndMonthKeyAndCategoryId(userId, monthKey, category.getId())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "budget-already-exists",
                    "A budget for this category and month already exists"
            );
        }

        BudgetEntity entity = new BudgetEntity(
                UUID.randomUUID(),
                userId,
                monthKey,
                category.getId(),
                request.limitPaise()
        );
        BudgetEntity saved = budgetRepository.saveAndFlush(entity);
        ExpenseTotals totals = loadExpenseMap(userId, monthKey).getOrDefault(
                new ExpenseKey(monthKey, category.getId()),
                ExpenseTotals.EMPTY
        );
        return toProgressResponse(saved, totals);
    }

    @Transactional
    public BudgetProgressResponse updateBudget(UUID budgetId, BudgetRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        BudgetEntity existing = findOwnedBudget(budgetId, userId);
        String monthKey = validateRequiredMonth(request.month());
        CategoryEntity category = validateExpenseCategory(request.categoryId(), userId, existing.getCategoryId());

        if (budgetRepository.existsByUserIdAndMonthKeyAndCategoryIdAndIdNot(userId, monthKey, category.getId(), budgetId)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "budget-already-exists",
                    "A budget for this category and month already exists"
            );
        }

        existing.updateDetails(monthKey, category.getId(), request.limitPaise());
        BudgetEntity saved = budgetRepository.saveAndFlush(existing);
        ExpenseTotals totals = loadExpenseMap(userId, monthKey).getOrDefault(
                new ExpenseKey(monthKey, category.getId()),
                ExpenseTotals.EMPTY
        );
        return toProgressResponse(saved, totals);
    }

    @Transactional
    public void deleteBudget(UUID budgetId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        BudgetEntity existing = findOwnedBudget(budgetId, userId);
        budgetRepository.delete(existing);
        budgetRepository.flush();
    }

    static BudgetStatus computeStatus(long spentPaise, long limitPaise) {
        if (spentPaise > limitPaise) {
            return BudgetStatus.exceeded;
        }
        BigInteger scaledSpent = BigInteger.valueOf(spentPaise).multiply(ONE_HUNDRED);
        BigInteger warningThreshold = BigInteger.valueOf(limitPaise).multiply(EIGHTY);
        if (scaledSpent.compareTo(warningThreshold) >= 0) {
            return BudgetStatus.warning;
        }
        return BudgetStatus.on_track;
    }

    private BudgetEntity findOwnedBudget(UUID budgetId, UUID userId) {
        return budgetRepository.findByIdAndUserId(budgetId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "budget-not-found",
                        "Budget not found"
                ));
    }

    private CategoryEntity validateExpenseCategory(UUID categoryId, UUID userId, UUID existingCategoryId) {
        CategoryEntity category = categoryRepository.findVisibleById(categoryId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "category-not-found",
                        "Category not found"
                ));

        if (category.getType() != CategoryType.expense) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "category-type-mismatch",
                    "Budgets can only be created for expense categories"
            );
        }

        boolean preservingExistingArchived = existingCategoryId != null && category.getId().equals(existingCategoryId);
        if (category.isArchived() && !preservingExistingArchived) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "category-archived",
                    "Archived categories cannot be assigned to budgets"
            );
        }
        return category;
    }

    private Map<ExpenseKey, ExpenseTotals> loadExpenseMap(UUID userId, String monthKey) {
        List<ExpenseAggregateProjection> projections =
                budgetRepository.summarizeExpensesByMonthAndCategory(userId.toString(), monthKey);
        return projections.stream()
                .collect(Collectors.toMap(
                        p -> new ExpenseKey(p.getMonthKey(), UUID.fromString(p.getCategoryId())),
                        p -> new ExpenseTotals(p.getSpentPaise(), p.getTxCount())
                ));
    }

    private static String normalizeOptionalMonth(String month) {
        if (month == null) {
            return null;
        }
        String trimmed = month.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return validateRequiredMonth(trimmed);
    }

    private static String validateRequiredMonth(String month) {
        if (month == null || !MONTH_KEY_PATTERN.matcher(month).matches()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-month-key",
                    "Month must be in YYYY-MM format"
            );
        }
        return month;
    }

    private static BudgetProgressResponse toProgressResponse(BudgetEntity budget, ExpenseTotals totals) {
        long limitPaise = budget.getLimitPaise();
        long spentPaise = totals.spentPaise();
        long remainingPaise = limitPaise - spentPaise;
        double percentUsed = limitPaise > 0 ? ((double) spentPaise / limitPaise) * 100.0 : 0.0;
        BudgetStatus status = computeStatus(spentPaise, limitPaise);

        return new BudgetProgressResponse(
                budget.getId(),
                budget.getMonthKey(),
                budget.getCategoryId(),
                limitPaise,
                spentPaise,
                remainingPaise,
                percentUsed,
                status,
                totals.txCount(),
                budget.getCreatedAt(),
                budget.getUpdatedAt()
        );
    }

    private static BudgetSummaryResponse summarize(List<BudgetProgressResponse> items) {
        long totalLimitPaise = 0L;
        long totalSpentPaise = 0L;
        int warningCount = 0;
        int exceededCount = 0;

        for (BudgetProgressResponse item : items) {
            totalLimitPaise += item.limitPaise();
            totalSpentPaise += item.spentPaise();
            if (item.status() == BudgetStatus.warning) {
                warningCount += 1;
            } else if (item.status() == BudgetStatus.exceeded) {
                exceededCount += 1;
            }
        }

        long totalRemainingPaise = totalLimitPaise - totalSpentPaise;
        double percentUsed = totalLimitPaise > 0 ? ((double) totalSpentPaise / totalLimitPaise) * 100.0 : 0.0;

        return new BudgetSummaryResponse(
                totalLimitPaise,
                totalSpentPaise,
                totalRemainingPaise,
                percentUsed,
                warningCount,
                exceededCount
        );
    }

    private record ExpenseKey(String monthKey, UUID categoryId) {
    }

    private record ExpenseTotals(long spentPaise, long txCount) {
        private static final ExpenseTotals EMPTY = new ExpenseTotals(0L, 0L);
    }
}
