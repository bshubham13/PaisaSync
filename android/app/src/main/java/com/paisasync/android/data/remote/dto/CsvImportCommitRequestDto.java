package com.paisasync.android.data.remote.dto;

import java.util.List;

/** Request payload matching backend CsvImportCommitRequest. */
public class CsvImportCommitRequestDto {
    public final String previewToken;
    public final String targetAccountId;
    public final String profile;
    public final CsvColumnMappingDto columnMapping;
    public final List<CsvRowOverrideDto> rowOverrides;

    public CsvImportCommitRequestDto(
            String previewToken,
            String targetAccountId,
            String profile,
            CsvColumnMappingDto columnMapping,
            List<CsvRowOverrideDto> rowOverrides
    ) {
        this.previewToken = previewToken;
        this.targetAccountId = targetAccountId;
        this.profile = profile;
        this.columnMapping = columnMapping;
        this.rowOverrides = rowOverrides;
    }

    public static class CsvRowOverrideDto {
        public final int rowNumber;
        public final String action;
        public final String classification;
        public final String categoryId;
        public final String counterpartyAccountId;
        public final String merchant;
        public final String description;

        public CsvRowOverrideDto(
                int rowNumber,
                String action,
                String classification,
                String categoryId,
                String counterpartyAccountId,
                String merchant,
                String description
        ) {
            this.rowNumber = rowNumber;
            this.action = action;
            this.classification = classification;
            this.categoryId = categoryId;
            this.counterpartyAccountId = counterpartyAccountId;
            this.merchant = merchant;
            this.description = description;
        }
    }
}
