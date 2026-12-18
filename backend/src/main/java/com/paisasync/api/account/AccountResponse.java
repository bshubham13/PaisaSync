package com.paisasync.api.account;

import java.time.Instant;
import java.util.UUID;

/** Response payload representing an account and its derived ledger balance. */
public record AccountResponse(
        UUID id,
        String name,
        AccountType type,
        long openingBalancePaise,
        long balancePaise,
        long transactionCount,
        Instant createdAt,
        Instant updatedAt
) {
}
