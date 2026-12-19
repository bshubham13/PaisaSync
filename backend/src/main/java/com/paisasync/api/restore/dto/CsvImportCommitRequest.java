package com.paisasync.api.restore.dto;

import com.paisasync.api.restore.dto.CsvImportPreviewRequest.ColumnMappingDto;
import com.paisasync.api.transaction.TransactionClassification;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Request payload for POST /api/v1/import/csv/commit. */
public record CsvImportCommitRequest(
        @NotBlank(message = "previewToken is required")
        String previewToken,
        @NotNull(message = "targetAccountId is required")
        UUID targetAccountId,
        CsvImportProfile profile,
        @Valid
        ColumnMappingDto columnMapping,
        @Valid
        List<CsvRowOverride> rowOverrides
) {
    public record CsvRowOverride(
            @NotNull(message = "rowNumber is required")
            Integer rowNumber,
            CsvRowAction action,
            TransactionClassification classification,
            UUID categoryId,
            UUID counterpartyAccountId,
            String merchant,
            String description
    ) {
    }
}
