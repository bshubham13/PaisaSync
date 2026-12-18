package com.paisasync.api.seed;

import java.util.UUID;

/** Summary returned by the explicit demo seed endpoint. */
public record DemoSeedResult(
        boolean enabled,
        UUID userId,
        int accountsCreated,
        int accountsSkipped,
        int transactionsCreated,
        int transactionsSkipped,
        int budgetsCreated,
        int budgetsSkipped,
        boolean alreadySeeded
) {
}
