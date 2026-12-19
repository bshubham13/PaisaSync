package com.paisasync.api.restore.dto;

import java.util.List;

public record RestoreItemPreview(
        RestoreEntityType entityType,
        String incomingId,
        String label,
        RestoreItemStatus status,
        String existingId,
        String reason,
        ConflictAction recommendedAction,
        List<ConflictAction> allowedActions,
        List<String> errors
) {
}
