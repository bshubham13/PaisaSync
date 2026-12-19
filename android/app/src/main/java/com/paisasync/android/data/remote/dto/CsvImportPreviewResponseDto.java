package com.paisasync.android.data.remote.dto;

import java.util.List;

/** Response payload matching backend CsvImportPreviewResponse. */
public class CsvImportPreviewResponseDto {
    public String previewToken;
    public String expiresAt;
    public String fileSha256;
    public String workspaceFingerprint;
    public String targetAccountId;
    public String detectedProfile;
    public String detectedDelimiter;
    public int headerRowNumber;
    public boolean fileAlreadyImported;
    public PreviewSummaryDto summary;
    public List<CsvRowPreviewDto> rows;

    public static class PreviewSummaryDto {
        public int totalDataRows;
        public int ignoredSummaryRows;
        public int readyCount;
        public int alreadyImportedCount;
        public int possibleDuplicateCount;
        public int invalidCount;
        public boolean canCommitDirectly;
    }

    public static class CsvRowPreviewDto {
        public int rowNumber;
        public String txDate;
        public String direction;
        public long amountPaise;
        public String rawNarration;
        public String suggestedMerchant;
        public String suggestedDescription;
        public String suggestedClassification;
        public String suggestedCategoryId;
        public String suggestedCategoryCode;
        public String status;
        public PossibleDuplicateTxDto possibleDuplicateTx;
        public List<String> errors;
    }

    public static class PossibleDuplicateTxDto {
        public String id;
        public String txDate;
        public long amountPaise;
        public String merchant;
        public String classification;
    }
}
