package com.paisasync.android.ui.overview;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.databinding.FragmentOverviewBinding;
import com.paisasync.android.databinding.ItemOverviewAccountBinding;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.FinancialOverview;
import java.util.Locale;

/** Overview dashboard displaying server-derived account balances, cashflow, and highlights. */
public class OverviewFragment extends Fragment {

    private FragmentOverviewBinding binding;
    private OverviewViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentOverviewBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        PaisaSyncApp app = (PaisaSyncApp) requireActivity().getApplication();
        AccountRepository accountRepo = app.getAccountRepository();
        AnalyticsRepository analyticsRepo = app.getAnalyticsRepository();

        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new OverviewViewModel(accountRepo, analyticsRepo);
            }
        }).get(OverviewViewModel.class);

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.loadOverview());
        binding.retryButton.setOnClickListener(v -> viewModel.loadOverview());
        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);

        if (viewModel.getState().getValue() == null) {
            viewModel.loadOverview();
        }
    }

    private void renderState(UiState<OverviewViewModel.OverviewData> state) {
        binding.swipeRefresh.setRefreshing(false);
        binding.loadingBar.setVisibility(View.GONE);
        binding.contentScroll.setVisibility(View.GONE);
        binding.emptyView.setVisibility(View.GONE);
        binding.errorView.setVisibility(View.GONE);

        if (state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.loadingBar.setVisibility(View.VISIBLE);
                break;
            case SUCCESS:
                binding.contentScroll.setVisibility(View.VISIBLE);
                bindData(state.getData());
                break;
            case EMPTY:
                binding.emptyView.setVisibility(View.VISIBLE);
                break;
            case ERROR:
                binding.errorView.setVisibility(View.VISIBLE);
                binding.errorText.setText(state.getErrorMessage() != null
                        ? state.getErrorMessage()
                        : "Could not load overview");
                break;
        }
    }

    private void bindData(@Nullable OverviewViewModel.OverviewData data) {
        if (data == null) {
            return;
        }

        if (data.isTotalBalanceOverflow() || data.getTotalBalancePaise() == null) {
            binding.totalBalanceText.setText("Unavailable (overflow)");
        } else {
            binding.totalBalanceText.setText(MoneyFormat.formatPaise(data.getTotalBalancePaise()));
        }

        binding.accountsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (Account account : data.getAccounts()) {
            ItemOverviewAccountBinding row = ItemOverviewAccountBinding.inflate(
                    inflater,
                    binding.accountsContainer,
                    false
            );
            row.rowAccountName.setText(account.getName());
            row.rowAccountBalance.setText(MoneyFormat.formatPaise(account.getBalancePaise()));
            binding.accountsContainer.addView(row.getRoot());
        }

        FinancialOverview ov = data.getOverview();
        if (ov != null) {
            binding.overviewIncomeText.setText(MoneyFormat.formatPaise(ov.getIncomePaise()));
            binding.overviewExpensesText.setText(MoneyFormat.formatPaise(ov.getExpensesPaise()));
            binding.overviewSavingsText.setText("Savings: " + MoneyFormat.formatPaise(ov.getSavingsPaise()));
            String rateLabel = ov.getSavingsRate() != null
                    ? String.format(Locale.ROOT, "%.1f%%", ov.getSavingsRate())
                    : "—";
            long count = ov.getTransactionCount();
            String txLabel = count == 1 ? "1 tx" : count + " tx";
            binding.overviewMetaText.setText("Savings rate: " + rateLabel + " · " + txLabel);
        } else {
            binding.overviewIncomeText.setText("—");
            binding.overviewExpensesText.setText("—");
            binding.overviewSavingsText.setText("Savings: —");
            binding.overviewMetaText.setText("Savings rate: —");
        }

        AnalyticsInsights insights = data.getInsights();
        if (insights != null && insights.getTopCategory() != null) {
            AnalyticsInsights.TopCategory top = insights.getTopCategory();
            binding.insightCard.setVisibility(View.VISIBLE);
            binding.topCategoryText.setText(String.format(
                    Locale.ROOT,
                    "Top category: %s (%s · %.1f%%)",
                    top.getCategoryName(),
                    MoneyFormat.formatPaise(top.getAmountPaise()),
                    top.getPercent()
            ));
            binding.avgSpendText.setText(
                    "Avg daily spend: "
                            + MoneyFormat.formatPaise(insights.getAverageDailySpendPaise())
                            + " · "
                            + insights.getActiveSpendingDays()
                            + " active days"
            );
        } else {
            binding.insightCard.setVisibility(View.GONE);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
