package com.paisasync.api.restore.dto;

import java.time.Instant;
import java.util.List;

public record JsonRestorePreviewResponse(
        String previewToken,
        Instant expiresAt,
        String fileSha256,
        String workspaceFingerprint,
        PreviewSummary summary,
        List<RestoreItemPreview> categories,
        List<RestoreItemPreview> accounts,
        List<RestoreItemPreview> transactions,
        List<RestoreItemPreview> budgets
) {
    public record PreviewSummary(
            int totalRecords,
            int validRecords,
            int createCount,
            int skipIdenticalCount,
            int conflictCount,
            int invalidCount,
            boolean canCommitDirectly
    ) {
    }
}
