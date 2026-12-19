package com.paisasync.android.data.remote.dto;

import java.util.List;

/** Request DTO matching backend JsonRestoreCommitRequest. */
public class JsonRestoreCommitRequestDto {
    public final String previewToken;
    public final List<ConflictResolutionDto> conflictResolutions;

    public JsonRestoreCommitRequestDto(String previewToken, List<ConflictResolutionDto> conflictResolutions) {
        this.previewToken = previewToken;
        this.conflictResolutions = conflictResolutions;
    }

    public static class ConflictResolutionDto {
        public final String entityType;
        public final String incomingId;
        public final String action;
        public final String targetExistingId;
        public final String newName;

        public ConflictResolutionDto(
                String entityType,
                String incomingId,
                String action,
                String targetExistingId,
                String newName
        ) {
            this.entityType = entityType;
            this.incomingId = incomingId;
            this.action = action;
            this.targetExistingId = targetExistingId;
            this.newName = newName;
        }
    }
}
