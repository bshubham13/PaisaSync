package com.paisasync.api.transaction;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** Request payload for creating or updating a transaction. */
public record TransactionRequest(
        TransactionClassification classification,

        LegacyTransactionType legacyType,

        @NotNull(message = "Amount is required")
        @Min(value = 1, message = "Amount must be greater than zero")
        Long amountPaise,

        @Size(max = 120, message = "Merchant must be 120 characters or fewer")
        String merchant,

        @NotNull(message = "Transaction date is required")
        LocalDate txDate,

        UUID categoryId,

        UUID accountId,

        UUID fromAccountId,

        UUID toAccountId,

        @Size(max = 240, message = "Description must be 240 characters or fewer")
        String description
) {
}
