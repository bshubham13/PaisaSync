package com.paisasync.api.restore.dto;

import java.util.UUID;

/** Response payload for POST /api/v1/import/csv/commit. */
public record CsvImportCommitResponse(
        UUID batchId,
        String fileSha256,
        UUID targetAccountId,
        boolean alreadyCommitted,
        int createdCount,
        int skippedCount,
        ClassificationBreakdown createdByClassification
) {
    public record ClassificationBreakdown(
            int expense,
            int income,
            int transfer,
            int loanReceived
    ) {
    }
}
