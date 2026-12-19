package com.paisasync.android.ui.overview;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.FinancialOverview;
import java.util.Collections;
import java.util.List;

/** ViewModel backing the Overview dashboard with server-derived balances and analytics. */
public class OverviewViewModel extends ViewModel {

    public static final class OverviewData {
        private final List<Account> accounts;
        private final Long totalBalancePaise;
        private final boolean totalBalanceOverflow;
        private final FinancialOverview overview;
        private final AnalyticsInsights insights;

        public OverviewData(
                List<Account> accounts,
                Long totalBalancePaise,
                boolean totalBalanceOverflow,
                FinancialOverview overview,
                AnalyticsInsights insights
        ) {
            this.accounts = accounts != null ? accounts : Collections.emptyList();
            this.totalBalancePaise = totalBalancePaise;
            this.totalBalanceOverflow = totalBalanceOverflow;
            this.overview = overview;
            this.insights = insights;
        }

        public List<Account> getAccounts() {
            return accounts;
        }

        public Long getTotalBalancePaise() {
            return totalBalancePaise;
        }

        public boolean isTotalBalanceOverflow() {
            return totalBalanceOverflow;
        }

        public FinancialOverview getOverview() {
            return overview;
        }

        public AnalyticsInsights getInsights() {
            return insights;
        }
    }

    private final AccountRepository accountRepository;
    private final AnalyticsRepository analyticsRepository;

    private final MutableLiveData<UiState<OverviewData>> state = new MutableLiveData<>();

    private long generation = 0L;
    private RequestHandle accountsHandle;
    private RequestHandle overviewHandle;
    private RequestHandle insightsHandle;

    private boolean accountsDone;
    private boolean overviewDone;
    private boolean insightsDone;
    private List<Account> latestAccounts = Collections.emptyList();
    private FinancialOverview latestOverview;
    private AnalyticsInsights latestInsights;
    private String firstError;

    public OverviewViewModel(AccountRepository accountRepository, AnalyticsRepository analyticsRepository) {
        this.accountRepository = accountRepository;
        this.analyticsRepository = analyticsRepository;
    }

    public LiveData<UiState<OverviewData>> getState() {
        return state;
    }

    public void loadOverview() {
        cancelAll();
        final long requestId = ++generation;
        accountsDone = false;
        overviewDone = false;
        insightsDone = false;
        latestAccounts = Collections.emptyList();
        latestOverview = null;
        latestInsights = null;
        firstError = null;

        state.setValue(UiState.loading());

        accountsHandle = accountRepository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
                if (requestId != generation) {
                    return;
                }
                accountsHandle = null;
                latestAccounts = data != null ? data : Collections.emptyList();
                accountsDone = true;
                publishIfReady();
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != generation) {
                    return;
                }
                accountsHandle = null;
                recordError(error);
                accountsDone = true;
                publishIfReady();
            }
        });

        overviewHandle = analyticsRepository.getOverview(
                AnalyticsRepository.TIMEFRAME_ALL,
                new ResultCallback<FinancialOverview>() {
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
                }
        );

        insightsHandle = analyticsRepository.getInsights(
                AnalyticsRepository.TIMEFRAME_ALL,
                new ResultCallback<AnalyticsInsights>() {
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
                }
        );
    }

    /** Overflow-safe sum of server-derived account balances; returns null on overflow. */
    public static Long safeSumBalances(List<Account> accounts) {
        long total = 0L;
        if (accounts == null) {
            return 0L;
        }
        try {
            for (Account account : accounts) {
                if (account != null) {
                    total = Math.addExact(total, account.getBalancePaise());
                }
            }
            return total;
        } catch (ArithmeticException ex) {
            return null;
        }
    }

    private void recordError(ApiError error) {
        if (firstError == null && error != null && error.getMessage() != null) {
            firstError = error.getMessage();
        }
    }

    private void publishIfReady() {
        if (!accountsDone || !overviewDone || !insightsDone) {
            return;
        }
        if (firstError != null) {
            state.setValue(UiState.error(firstError));
            return;
        }
        boolean noAccounts = latestAccounts.isEmpty();
        boolean noTx = latestOverview == null || latestOverview.getTransactionCount() == 0L;
        if (noAccounts && noTx) {
            state.setValue(UiState.empty());
            return;
        }
        Long sum = safeSumBalances(latestAccounts);
        boolean overflow = sum == null;
        state.setValue(UiState.success(new OverviewData(
                latestAccounts,
                sum,
                overflow,
                latestOverview,
                latestInsights
        )));
    }

    private void cancelAll() {
        if (accountsHandle != null) {
            accountsHandle.cancel();
            accountsHandle = null;
        }
        if (overviewHandle != null) {
            overviewHandle.cancel();
            overviewHandle = null;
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
        cancelAll();
    }
}
