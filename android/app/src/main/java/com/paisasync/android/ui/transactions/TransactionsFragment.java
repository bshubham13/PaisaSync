package com.paisasync.android.ui.transactions;

import com.paisasync.android.ui.common.BasePlaceholderFragment;

public class TransactionsFragment extends BasePlaceholderFragment {

    @Override
    protected String screenTitle() {
        return "Transactions";
    }

    @Override
    protected String targetEndpoint() {
        return "/api/v1/transactions";
    }
}
