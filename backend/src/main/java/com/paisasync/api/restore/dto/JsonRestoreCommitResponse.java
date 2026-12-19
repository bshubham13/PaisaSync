package com.paisasync.api.restore.dto;

import java.util.UUID;

public record JsonRestoreCommitResponse(
        UUID batchId,
        String fileSha256,
        boolean alreadyCommitted,
        EntityCounts created,
        EntityCounts skipped,
        EntityCounts resolved
) {
    public record EntityCounts(
            int categories,
            int accounts,
            int transactions,
            int budgets
    ) {
    }
}
