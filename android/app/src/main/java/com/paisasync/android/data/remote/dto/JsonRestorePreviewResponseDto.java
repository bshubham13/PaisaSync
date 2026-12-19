package com.paisasync.android.data.remote.dto;

import java.util.List;

/** Response DTO matching backend JsonRestorePreviewResponse. */
public class JsonRestorePreviewResponseDto {
    public String previewToken;
    public String expiresAt;
    public String fileSha256;
    public String workspaceFingerprint;
    public PreviewSummaryDto summary;
    public List<RestoreItemPreviewDto> categories;
    public List<RestoreItemPreviewDto> accounts;
    public List<RestoreItemPreviewDto> transactions;
    public List<RestoreItemPreviewDto> budgets;

    public static class PreviewSummaryDto {
        public int totalRecords;
        public int validRecords;
        public int createCount;
        public int skipIdenticalCount;
        public int conflictCount;
        public int invalidCount;
        public boolean canCommitDirectly;
    }

    public static class RestoreItemPreviewDto {
        public String entityType;
        public String incomingId;
        public String label;
        public String status;
        public String existingId;
        public String reason;
        public String recommendedAction;
        public List<String> allowedActions;
        public List<String> errors;
    }
}
