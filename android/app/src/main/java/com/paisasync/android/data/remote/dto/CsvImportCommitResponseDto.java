package com.paisasync.android.data.remote.dto;

/** Response payload matching backend CsvImportCommitResponse. */
public class CsvImportCommitResponseDto {
    public String batchId;
    public String fileSha256;
    public String targetAccountId;
    public boolean alreadyCommitted;
    public int createdCount;
    public int skippedCount;
    public ClassificationBreakdownDto createdByClassification;

    public static class ClassificationBreakdownDto {
        public int expense;
        public int income;
        public int transfer;
        public int loanReceived;
    }
}
