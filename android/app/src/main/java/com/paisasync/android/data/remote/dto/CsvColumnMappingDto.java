package com.paisasync.android.data.remote.dto;

/** Column mapping configuration matching backend CsvImportPreviewRequest.ColumnMappingDto. */
public class CsvColumnMappingDto {
    public final String delimiter;
    public final String dateColumn;
    public final String dateFormat;
    public final String narrationColumn;
    public final String amountMode;
    public final String debitColumn;
    public final String creditColumn;
    public final String amountColumn;
    public final String drCrColumn;

    public CsvColumnMappingDto(
            String delimiter,
            String dateColumn,
            String dateFormat,
            String narrationColumn,
            String amountMode,
            String debitColumn,
            String creditColumn,
            String amountColumn,
            String drCrColumn
    ) {
        this.delimiter = delimiter;
        this.dateColumn = dateColumn;
        this.dateFormat = dateFormat;
        this.narrationColumn = narrationColumn;
        this.amountMode = amountMode;
        this.debitColumn = debitColumn;
        this.creditColumn = creditColumn;
        this.amountColumn = amountColumn;
        this.drCrColumn = drCrColumn;
    }
}
