package com.paisasync.android.ui.budgets;

import com.paisasync.android.ui.common.BasePlaceholderFragment;

public class BudgetsFragment extends BasePlaceholderFragment {

    @Override
    protected String screenTitle() {
        return "Budgets";
    }

    @Override
    protected String targetEndpoint() {
        return "/api/v1/budgets";
    }
}
