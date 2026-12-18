package com.paisasync.api.transaction;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Response payload representing a persisted transaction. */
public record TransactionResponse(
        UUID id,
        TransactionClassification classification,
        LegacyTransactionType legacyType,
        long amountPaise,
        String merchant,
        LocalDate txDate,
        UUID categoryId,
        UUID accountId,
        UUID fromAccountId,
        UUID toAccountId,
        String description,
        Instant createdAt,
        Instant updatedAt
) {
}
