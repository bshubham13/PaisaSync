package com.paisasync.api.restore.dto;

import java.util.List;

/** Strict representation of PaisaSync schemaVersion 1 JSON backup exports. */
public record JsonBackupPayload(
        Integer schemaVersion,
        String backupId,
        String exportedAt,
        String snapshotConsistency,
        String currency,
        BackupFilters filters,
        List<BackupAccount> accounts,
        List<BackupCategory> categories,
        List<BackupBudget> budgets,
        List<BackupTransaction> transactions
) {
    public record BackupFilters(
            String scope,
            String fromDate,
            String toDate
    ) {
    }

    public record BackupAccount(
            String id,
            String name,
            String type,
            Long openingBalancePaise,
            // Derived fields present in exports (ignored on restore)
            Long balancePaise,
            Long transactionCount
    ) {
    }

    public record BackupCategory(
            String id,
            String code,
            String name,
            String type,
            Boolean isBuiltIn,
            Boolean isArchived,
            String iconKey,
            String accentClass,
            // Derived fields present in exports (ignored on restore)
            Boolean inUse
    ) {
    }

    public record BackupBudget(
            String id,
            String month,
            String categoryId,
            Long limitPaise,
            // Derived fields present in exports (ignored on restore)
            String categoryName,
            Boolean categoryArchived,
            Long spentPaise,
            Long remainingPaise,
            Double percentUsed,
            String status,
            Long transactionCount
    ) {
    }

    public record BackupTransaction(
            String id,
            String txDate,
            String classification,
            String legacyType,
            String merchant,
            String categoryId,
            String accountId,
            String fromAccountId,
            String toAccountId,
            Long amountPaise,
            String description,
            // Derived fields present in exports (ignored on restore)
            String categoryName,
            Boolean categoryArchived,
            String accountName,
            String fromAccountName,
            String toAccountName
    ) {
    }
}
