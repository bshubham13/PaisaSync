package com.paisasync.android.domain.model;

import java.util.Collections;
import java.util.List;

/** Wrapper holding monthly budget progress items and server-derived summary. */
public final class BudgetList {
    private final List<Budget> items;
    private final BudgetSummary summary;

    public BudgetList(List<Budget> items, BudgetSummary summary) {
        this.items = items != null ? Collections.unmodifiableList(items) : Collections.emptyList();
        this.summary = summary;
    }

    public List<Budget> getItems() {
        return items;
    }

    public BudgetSummary getSummary() {
        return summary;
    }
}
