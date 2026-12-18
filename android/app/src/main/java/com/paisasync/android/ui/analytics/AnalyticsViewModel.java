package com.paisasync.android.ui.analytics;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.SpendingTrend;
import java.util.Collections;
import java.util.List;

/** ViewModel coordinating all six read-only PaisaSync Analytics endpoints. */
public class AnalyticsViewModel extends ViewModel {

    public static final class AnalyticsData {
        private final FinancialOverview overview;
        private final List<CategoryExpense> categories;
        private final List<MonthlyComparison> monthly;
        private final SpendingTrend trend;
        private final AnalyticsInsights insights;

        public AnalyticsData(
                FinancialOverview overview,
                List<CategoryExpense> categories,
                List<MonthlyComparison> monthly,
                SpendingTrend trend,
                AnalyticsInsights insights
        ) {
            this.overview = overview;
            this.categories = categories != null ? categories : Collections.emptyList();
            this.monthly = monthly != null ? monthly : Collections.emptyList();
            this.trend = trend;
            this.insights = insights;
        }

        public FinancialOverview getOverview() {
            return overview;
        }

        public List<CategoryExpense> getCategories() {
            return categories;
        }

        public List<MonthlyComparison> getMonthly() {
            return monthly;
        }

        public SpendingTrend getTrend() {
            return trend;
        }

        public AnalyticsInsights getInsights() {
            return insights;
        }
    }

    private final AnalyticsRepository repository;

    private final MutableLiveData<UiState<AnalyticsData>> state = new MutableLiveData<>();
    private final MutableLiveData<List<String>> availableMonths = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<String> selectedTimeframe = new MutableLiveData<>(AnalyticsRepository.TIMEFRAME_ALL);

    private long generation = 0L;
    private long monthsGeneration = 0L;

    private RequestHandle monthsHandle;
    private RequestHandle overviewHandle;
    private RequestHandle categoriesHandle;
    private RequestHandle monthlyHandle;
    private RequestHandle trendHandle;
    private RequestHandle insightsHandle;

    private boolean overviewDone;
    private boolean categoriesDone;
    private boolean monthlyDone;
    private boolean trendDone;
    private boolean insightsDone;

    private FinancialOverview latestOverview;
    private List<CategoryExpense> latestCategories = Collections.emptyList();
    private List<MonthlyComparison> latestMonthly = Collections.emptyList();
    private SpendingTrend latestTrend;
    private AnalyticsInsights latestInsights;
    private String firstError;

    public AnalyticsViewModel(AnalyticsRepository repository) {
        this.repository = repository;
    }

    public LiveData<UiState<AnalyticsData>> getState() {
        return state;
    }

    public LiveData<List<String>> getAvailableMonths() {
        return availableMonths;
    }

    public LiveData<String> getSelectedTimeframe() {
        return selectedTimeframe;
    }

    public String getCurrentTimeframe() {
        String current = selectedTimeframe.getValue();
        return (current == null || current.trim().isEmpty()) ? AnalyticsRepository.TIMEFRAME_ALL : current;
    }

    public void restoreTimeframeWithoutReload(String timeframe) {
        if (timeframe != null && !timeframe.trim().isEmpty()) {
            selectedTimeframe.setValue(timeframe.trim());
        }
    }

    public void setTimeframe(String timeframe) {
        String normalized = (timeframe == null || timeframe.trim().isEmpty())
                ? AnalyticsRepository.TIMEFRAME_ALL
                : timeframe.trim();
        if (normalized.equals(selectedTimeframe.getValue())) {
            return;
        }
        selectedTimeframe.setValue(normalized);
        loadAnalytics();
    }

    public void refreshAll() {
        loadMonths();
        loadAnalytics();
    }

    public void loadMonths() {
        if (monthsHandle != null) {
            monthsHandle.cancel();
            monthsHandle = null;
        }
        final long requestId = ++monthsGeneration;
        monthsHandle = repository.getAvailableMonths(new ResultCallback<List<String>>() {
            @Override
            public void onSuccess(List<String> data) {
                if (requestId != monthsGeneration) {
                    return;
                }
                monthsHandle = null;
                availableMonths.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != monthsGeneration) {
                    return;
                }
                monthsHandle = null;
            }
        });
    }

    public void loadAnalytics() {
        cancelAnalyticsHandles();
        final long requestId = ++generation;
        final String tf = getCurrentTimeframe();

        overviewDone = false;
        categoriesDone = false;
        monthlyDone = false;
        trendDone = false;
        insightsDone = false;

        latestOverview = null;
        latestCategories = Collections.emptyList();
        latestMonthly = Collections.emptyList();
        latestTrend = null;
        latestInsights = null;
        firstError = null;

        state.setValue(UiState.loading());

        overviewHandle = repository.getOverview(tf, new ResultCallback<FinancialOverview>() {
            @Override
            public void onSuccess(FinancialOverview data) {
                if (requestId != generation) {
                    return;
                }
                overviewHandle = null;
                latestOverview = data;
                overviewDone = true;
                publishIfReady();
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != generation) {
                    return;
                }
                overviewHandle = null;
                recordError(error);
                overviewDone = true;
                publishIfReady();
            }
        });

        categoriesHandle = repository.getCategoryExpenses(tf, new ResultCallback<List<CategoryExpense>>() {
            @Override
            public void onSuccess(List<CategoryExpense> data) {
                if (requestId != generation) {
                    return;
                }
                categoriesHandle = null;
                latestCategories = data != null ? data : Collections.emptyList();
                categoriesDone = true;
                publishIfReady();
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != generation) {
                    return;
                }
                categoriesHandle = null;
                recordError(error);
                categoriesDone = true;
                publishIfReady();
            }
        });

        monthlyHandle = repository.getMonthlyComparison(tf, new ResultCallback<List<MonthlyComparison>>() {
            @Override
            public void onSuccess(List<MonthlyComparison> data) {
                if (requestId != generation) {
                    return;
                }
                monthlyHandle = null;
                latestMonthly = data != null ? data : Collections.emptyList();
                monthlyDone = true;
                publishIfReady();
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != generation) {
                    return;
                }
                monthlyHandle = null;
                recordError(error);
                monthlyDone = true;
                publishIfReady();
            }
        });

        trendHandle = repository.getSpendingTrend(tf, new ResultCallback<SpendingTrend>() {
            @Override
            public void onSuccess(SpendingTrend data) {
                if (requestId != generation) {
                    return;
                }
                trendHandle = null;
                latestTrend = data;
                trendDone = true;
                publishIfReady();
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != generation) {
                    return;
                }
                trendHandle = null;
                recordError(error);
                trendDone = true;
                publishIfReady();
            }
        });

        insightsHandle = repository.getInsights(tf, new ResultCallback<AnalyticsInsights>() {
            @Override
            public void onSuccess(AnalyticsInsights data) {
                if (requestId != generation) {
                    return;
                }
                insightsHandle = null;
                latestInsights = data;
                insightsDone = true;
                publishIfReady();
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != generation) {
                    return;
                }
                insightsHandle = null;
                recordError(error);
                insightsDone = true;
                publishIfReady();
            }
        });
    }

    private void recordError(ApiError error) {
        if (firstError == null && error != null && error.getMessage() != null) {
            firstError = error.getMessage();
        }
    }

    private void publishIfReady() {
        if (!overviewDone || !categoriesDone || !monthlyDone || !trendDone || !insightsDone) {
            return;
        }
        if (firstError != null) {
            state.setValue(UiState.error(firstError));
            return;
        }
        boolean hasNoTx = latestOverview == null || latestOverview.getTransactionCount() == 0L;
        if (hasNoTx && latestCategories.isEmpty() && latestMonthly.isEmpty()) {
            state.setValue(UiState.empty());
            return;
        }
        state.setValue(UiState.success(new AnalyticsData(
                latestOverview,
                latestCategories,
                latestMonthly,
                latestTrend,
                latestInsights
        )));
    }

    private void cancelAnalyticsHandles() {
        if (overviewHandle != null) {
            overviewHandle.cancel();
            overviewHandle = null;
        }
        if (categoriesHandle != null) {
            categoriesHandle.cancel();
            categoriesHandle = null;
        }
        if (monthlyHandle != null) {
            monthlyHandle.cancel();
            monthlyHandle = null;
        }
        if (trendHandle != null) {
            trendHandle.cancel();
            trendHandle = null;
        }
        if (insightsHandle != null) {
            insightsHandle.cancel();
            insightsHandle = null;
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        generation++;
        monthsGeneration++;
        if (monthsHandle != null) {
            monthsHandle.cancel();
            monthsHandle = null;
        }
        cancelAnalyticsHandles();
    }
}
