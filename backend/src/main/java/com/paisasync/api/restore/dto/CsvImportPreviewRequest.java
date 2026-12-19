package com.paisasync.api.restore.dto;

import com.paisasync.api.csv.CsvColumnMapping.AmountMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Request payload for POST /api/v1/import/csv/preview. */
public record CsvImportPreviewRequest(
        @NotNull(message = "targetAccountId is required")
        UUID targetAccountId,
        CsvImportProfile profile,
        @Valid
        ColumnMappingDto columnMapping
) {
    public record ColumnMappingDto(
            String delimiter,
            String dateColumn,
            String dateFormat,
            String narrationColumn,
            AmountMode amountMode,
            String debitColumn,
            String creditColumn,
            String amountColumn,
            String drCrColumn
    ) {
    }
}
