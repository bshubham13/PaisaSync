package com.paisasync.api.analytics;

/** Financial overview totals in integer paise (INCOME and EXPENSE only). */
public record FinancialOverviewResponse(
        long incomePaise,
        long expensesPaise,
        long savingsPaise,
        Double savingsRate,
        long transactionCount
) {
}
