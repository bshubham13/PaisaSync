package com.paisasync.android.ui.analytics;

import com.paisasync.android.ui.common.BasePlaceholderFragment;

public class AnalyticsFragment extends BasePlaceholderFragment {

    @Override
    protected String screenTitle() {
        return "Analytics";
    }

    @Override
    protected String targetEndpoint() {
        return "/api/v1/analytics/*";
    }
}
