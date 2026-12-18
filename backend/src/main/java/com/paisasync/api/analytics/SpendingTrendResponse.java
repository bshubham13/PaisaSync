package com.paisasync.api.analytics;

import java.util.List;

/** Adaptive daily/monthly EXPENSE spending trend response. */
public record SpendingTrendResponse(
        TrendGranularity granularity,
        List<SpendingTrendPointResponse> points
) {
}
