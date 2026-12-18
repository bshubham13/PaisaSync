package com.paisasync.api.budget;

import java.util.List;

/** Wrapper response containing budget progress items and their aggregate summary. */
public record BudgetListResponse(
        List<BudgetProgressResponse> items,
        BudgetSummaryResponse summary
) {
}
