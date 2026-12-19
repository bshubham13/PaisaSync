package com.paisasync.api.restore.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record JsonRestoreCommitRequest(
        @NotBlank String previewToken,
        @Valid List<ConflictResolution> conflictResolutions
) {
    public record ConflictResolution(
            @NotNull RestoreEntityType entityType,
            @NotBlank String incomingId,
            @NotNull ConflictAction action,
            UUID targetExistingId,
            String newName
    ) {
    }
}
