package com.paisasync.api.budget;

/** Aggregate summary across returned budget items in integer paise. */
public record BudgetSummaryResponse(
        long totalLimitPaise,
        long totalSpentPaise,
        long totalRemainingPaise,
        double percentUsed,
        int warningCount,
        int exceededCount
) {
}
