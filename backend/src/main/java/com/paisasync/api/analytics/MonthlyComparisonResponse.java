package com.paisasync.api.analytics;

/** Chronological monthly income vs. expense comparison point in integer paise. */
public record MonthlyComparisonResponse(
        String monthKey,
        String label,
        long incomePaise,
        long expensesPaise,
        long savingsPaise
) {
}
