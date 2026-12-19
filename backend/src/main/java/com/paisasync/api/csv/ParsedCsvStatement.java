package com.paisasync.api.csv;

import java.time.LocalDate;
import java.util.List;

/** Immutable result of parsing a bank CSV statement before database/idempotency matching. */
public record ParsedCsvStatement(
        String fileSha256,
        char detectedDelimiter,
        int headerRowNumber,
        int totalRawRecords,
        int ignoredSummaryRows,
        List<ParsedCsvRow> rows
) {
    public enum Direction {
        DEBIT,
        CREDIT
    }

    public record ParsedCsvRow(
            int rowNumber,
            LocalDate txDate,
            Direction direction,
            long amountPaise,
            String rawNarration,
            List<String> errors
    ) {
        public boolean isValid() {
            return errors == null || errors.isEmpty();
        }
    }
}
