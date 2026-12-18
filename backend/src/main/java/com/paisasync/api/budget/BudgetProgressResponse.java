package com.paisasync.api.budget;

import java.time.Instant;
import java.util.UUID;

/** Budget enriched with derived EXPENSE-only spending progress in integer paise. */
public record BudgetProgressResponse(
        UUID id,
        String month,
        UUID categoryId,
        long limitPaise,
        long spentPaise,
        long remainingPaise,
        double percentUsed,
        BudgetStatus status,
        long transactionCount,
        Instant createdAt,
        Instant updatedAt
) {
}
