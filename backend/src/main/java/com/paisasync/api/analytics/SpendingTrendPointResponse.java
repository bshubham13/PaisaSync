package com.paisasync.api.analytics;

/** Single point in a daily or monthly EXPENSE spending trend series. */
public record SpendingTrendPointResponse(
        String key,
        String label,
        long expensesPaise,
        long transactionCount
) {
}
