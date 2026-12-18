package com.paisasync.android.ui.overview;

import com.paisasync.android.ui.common.BasePlaceholderFragment;

public class OverviewFragment extends BasePlaceholderFragment {

    @Override
    protected String screenTitle() {
        return "Overview";
    }

    @Override
    protected String targetEndpoint() {
        return "/api/v1/analytics/overview";
    }
}
