package com.paisasync.api.restore.dto;

import com.paisasync.api.csv.ParsedCsvStatement.Direction;
import com.paisasync.api.transaction.TransactionClassification;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Response payload for POST /api/v1/import/csv/preview. */
public record CsvImportPreviewResponse(
        String previewToken,
        Instant expiresAt,
        String fileSha256,
        String workspaceFingerprint,
        UUID targetAccountId,
        CsvImportProfile detectedProfile,
        String detectedDelimiter,
        int headerRowNumber,
        boolean fileAlreadyImported,
        PreviewSummary summary,
        List<CsvRowPreview> rows
) {
    public record PreviewSummary(
            int totalDataRows,
            int ignoredSummaryRows,
            int readyCount,
            int alreadyImportedCount,
            int possibleDuplicateCount,
            int invalidCount,
            boolean canCommitDirectly
    ) {
    }

    public record CsvRowPreview(
            int rowNumber,
            LocalDate txDate,
            Direction direction,
            long amountPaise,
            String rawNarration,
            String suggestedMerchant,
            String suggestedDescription,
            TransactionClassification suggestedClassification,
            UUID suggestedCategoryId,
            String suggestedCategoryCode,
            CsvRowStatus status,
            PossibleDuplicateTx possibleDuplicateTx,
            List<String> errors
    ) {
    }

    public record PossibleDuplicateTx(
            UUID id,
            LocalDate txDate,
            long amountPaise,
            String merchant,
            TransactionClassification classification
    ) {
    }
}
