package com.paisasync.api.analytics;

import java.util.UUID;

/** Category-wise EXPENSE breakdown entry in integer paise. */
public record CategoryExpenseResponse(
        UUID categoryId,
        String categoryName,
        long amountPaise,
        double percent,
        long transactionCount
) {
}
