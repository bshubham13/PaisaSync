package com.paisasync.api.analytics;

import java.time.LocalDate;
import java.util.UUID;

/** Deterministic financial insights derived strictly from EXPENSE/INCOME transactions. */
public record AnalyticsInsightsResponse(
        TopCategoryInsight topCategory,
        LargestExpenseInsight largestExpense,
        long averageDailySpendPaise,
        int activeSpendingDays,
        MonthOverMonthInsight monthOverMonth
) {

    public record TopCategoryInsight(
            UUID categoryId,
            String categoryName,
            long amountPaise,
            double percent
    ) {
    }

    public record LargestExpenseInsight(
            String merchant,
            UUID categoryId,
            String categoryName,
            LocalDate txDate,
            long amountPaise
    ) {
    }

    public record MonthOverMonthInsight(
            String currentMonth,
            String previousMonth,
            long currentExpensesPaise,
            long previousExpensesPaise,
            long deltaAmountPaise,
            Double deltaPercent
    ) {
    }
}
