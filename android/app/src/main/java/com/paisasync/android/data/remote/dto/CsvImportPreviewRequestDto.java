package com.paisasync.android.data.remote.dto;

/** Request payload matching backend CsvImportPreviewRequest. */
public class CsvImportPreviewRequestDto {
    public final String targetAccountId;
    public final String profile;
    public final CsvColumnMappingDto columnMapping;

    public CsvImportPreviewRequestDto(
            String targetAccountId,
            String profile,
            CsvColumnMappingDto columnMapping
    ) {
        this.targetAccountId = targetAccountId;
        this.profile = profile;
        this.columnMapping = columnMapping;
    }
}
