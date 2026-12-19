package com.paisasync.android.ui.analytics;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.databinding.FragmentAnalyticsBinding;
import com.paisasync.android.databinding.ItemCategoryExpenseBinding;
import com.paisasync.android.databinding.ItemMonthlyComparisonBinding;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.SpendingTrend;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Analytics screen displaying all six server-derived financial analytics views. */
public class AnalyticsFragment extends Fragment {

    private static final String STATE_TIMEFRAME = "selected_analytics_timeframe";
    private static final String SPINNER_PLACEHOLDER = "Select a specific month…";

    private FragmentAnalyticsBinding binding;
    private AnalyticsViewModel viewModel;
    private boolean suppressingChip = false;
    private boolean suppressingSpinner = false;
    private List<String> spinnerMonths = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAnalyticsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        AnalyticsRepository repository = ((PaisaSyncApp) requireActivity().getApplication())
                .getAnalyticsRepository();
        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new AnalyticsViewModel(repository);
            }
        }).get(AnalyticsViewModel.class);

        if (savedInstanceState != null && viewModel.getState().getValue() == null) {
            viewModel.restoreTimeframeWithoutReload(savedInstanceState.getString(STATE_TIMEFRAME, null));
        }

        syncTimeframeControls(viewModel.getCurrentTimeframe());
        binding.timeframeChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (suppressingChip || checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chip3m) {
                viewModel.setTimeframe(AnalyticsRepository.TIMEFRAME_3M);
            } else if (id == R.id.chip6m) {
                viewModel.setTimeframe(AnalyticsRepository.TIMEFRAME_6M);
            } else if (id == R.id.chip12m) {
                viewModel.setTimeframe(AnalyticsRepository.TIMEFRAME_12M);
            } else {
                viewModel.setTimeframe(AnalyticsRepository.TIMEFRAME_ALL);
            }
        });

        binding.monthSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                if (suppressingSpinner || position <= 0 || position > spinnerMonths.size()) {
                    return;
                }
                viewModel.setTimeframe(spinnerMonths.get(position - 1));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.refreshAll());
        binding.retryButton.setOnClickListener(v -> viewModel.refreshAll());

        viewModel.getSelectedTimeframe().observe(getViewLifecycleOwner(), this::syncTimeframeControls);
        viewModel.getAvailableMonths().observe(getViewLifecycleOwner(), this::bindMonthsSpinner);
        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);

        if (viewModel.getState().getValue() == null) {
            viewModel.refreshAll();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (viewModel != null) {
            outState.putString(STATE_TIMEFRAME, viewModel.getCurrentTimeframe());
        }
    }

    private void bindMonthsSpinner(List<String> months) {
        if (binding == null) {
            return;
        }
        spinnerMonths = months != null ? new ArrayList<>(months) : new ArrayList<>();
        if (spinnerMonths.isEmpty()) {
            binding.monthSpinner.setVisibility(View.GONE);
            return;
        }
        binding.monthSpinner.setVisibility(View.VISIBLE);
        List<String> labels = new ArrayList<>();
        labels.add(SPINNER_PLACEHOLDER);
        labels.addAll(spinnerMonths);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        suppressingSpinner = true;
        binding.monthSpinner.setAdapter(adapter);
        syncSpinnerSelection(viewModel.getCurrentTimeframe());
        suppressingSpinner = false;
    }

    private void syncTimeframeControls(String timeframe) {
        if (binding == null) {
            return;
        }
        suppressingChip = true;
        if (AnalyticsRepository.TIMEFRAME_3M.equals(timeframe)) {
            binding.timeframeChipGroup.check(R.id.chip3m);
        } else if (AnalyticsRepository.TIMEFRAME_6M.equals(timeframe)) {
            binding.timeframeChipGroup.check(R.id.chip6m);
        } else if (AnalyticsRepository.TIMEFRAME_12M.equals(timeframe)) {
            binding.timeframeChipGroup.check(R.id.chip12m);
        } else if (AnalyticsRepository.TIMEFRAME_ALL.equals(timeframe)) {
            binding.timeframeChipGroup.check(R.id.chipAll);
        } else {
            binding.timeframeChipGroup.clearCheck();
        }
        suppressingChip = false;

        suppressingSpinner = true;
        syncSpinnerSelection(timeframe);
        suppressingSpinner = false;
    }

    private void syncSpinnerSelection(String timeframe) {
        int index = spinnerMonths.indexOf(timeframe);
        if (index >= 0) {
            binding.monthSpinner.setSelection(index + 1);
        } else {
            binding.monthSpinner.setSelection(0);
        }
    }

    private void renderState(UiState<AnalyticsViewModel.AnalyticsData> state) {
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
                bindAnalytics(state.getData());
                break;
            case EMPTY:
                binding.emptyView.setVisibility(View.VISIBLE);
                break;
            case ERROR:
                binding.errorView.setVisibility(View.VISIBLE);
                binding.errorText.setText(state.getErrorMessage() != null
                        ? state.getErrorMessage()
                        : "Could not load analytics");
                break;
        }
    }

    private void bindAnalytics(@Nullable AnalyticsViewModel.AnalyticsData data) {
        if (data == null) {
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(requireContext());

        FinancialOverview ov = data.getOverview();
        if (ov != null) {
            binding.kpiIncome.setText("Income: " + MoneyFormat.formatPaise(ov.getIncomePaise()));
            binding.kpiExpenses.setText("Expenses: " + MoneyFormat.formatPaise(ov.getExpensesPaise()));
            binding.kpiSavings.setText("Savings: " + MoneyFormat.formatPaise(ov.getSavingsPaise()));
            String rate = ov.getSavingsRate() != null
                    ? String.format(Locale.ROOT, "%.1f%%", ov.getSavingsRate())
                    : "—";
            long count = ov.getTransactionCount();
            binding.kpiMeta.setText("Savings rate: " + rate + " · " + count + (count == 1 ? " tx" : " tx"));
        }

        binding.categoriesContainer.removeAllViews();
        if (data.getCategories().isEmpty()) {
            addEmptySectionLabel(binding.categoriesContainer, "No expenses in this timeframe.");
        } else {
            for (CategoryExpense cat : data.getCategories()) {
                ItemCategoryExpenseBinding row = ItemCategoryExpenseBinding.inflate(
                        inflater,
                        binding.categoriesContainer,
                        false
                );
                row.catRowName.setText(cat.getCategoryName());
                row.catRowValue.setText(String.format(
                        Locale.ROOT,
                        "%s (%.1f%%)",
                        MoneyFormat.formatPaise(cat.getAmountPaise()),
                        cat.getPercent()
                ));
                int progress = (int) Math.max(0L, Math.min(100L, Math.round(cat.getPercent())));
                row.catRowProgress.setProgressCompat(progress, false);
                binding.categoriesContainer.addView(row.getRoot());
            }
        }

        binding.monthlyContainer.removeAllViews();
        if (data.getMonthly().isEmpty()) {
            addEmptySectionLabel(binding.monthlyContainer, "No monthly comparison data.");
        } else {
            long maxMonthly = 0L;
            for (MonthlyComparison m : data.getMonthly()) {
                maxMonthly = Math.max(maxMonthly, Math.max(m.getIncomePaise(), m.getExpensesPaise()));
            }
            for (MonthlyComparison m : data.getMonthly()) {
                ItemMonthlyComparisonBinding row = ItemMonthlyComparisonBinding.inflate(
                        inflater,
                        binding.monthlyContainer,
                        false
                );
                row.monthRowLabel.setText(m.getLabel());
                row.monthRowTotals.setText(
                        MoneyFormat.formatPaise(m.getIncomePaise())
                                + " / "
                                + MoneyFormat.formatPaise(m.getExpensesPaise())
                );
                int incomePct = maxMonthly > 0L ? (int) Math.round((m.getIncomePaise() * 100.0) / maxMonthly) : 0;
                int expensePct = maxMonthly > 0L ? (int) Math.round((m.getExpensesPaise() * 100.0) / maxMonthly) : 0;
                row.monthIncomeBar.setProgressCompat(Math.max(0, Math.min(100, incomePct)), false);
                row.monthExpenseBar.setProgressCompat(Math.max(0, Math.min(100, expensePct)), false);
                binding.monthlyContainer.addView(row.getRoot());
            }
        }

        binding.trendContainer.removeAllViews();
        SpendingTrend trend = data.getTrend();
        if (trend != null && !trend.getPoints().isEmpty()) {
            binding.trendTitle.setText("Spending trend (" + trend.getGranularity() + ")");
            long maxTrend = 0L;
            for (SpendingTrend.Point p : trend.getPoints()) {
                maxTrend = Math.max(maxTrend, p.getExpensesPaise());
            }
            for (SpendingTrend.Point p : trend.getPoints()) {
                ItemCategoryExpenseBinding row = ItemCategoryExpenseBinding.inflate(
                        inflater,
                        binding.trendContainer,
                        false
                );
                row.catRowName.setText(p.getLabel());
                row.catRowValue.setText(MoneyFormat.formatPaise(p.getExpensesPaise()));
                int pct = maxTrend > 0L ? (int) Math.round((p.getExpensesPaise() * 100.0) / maxTrend) : 0;
                row.catRowProgress.setProgressCompat(Math.max(0, Math.min(100, pct)), false);
                binding.trendContainer.addView(row.getRoot());
            }
        } else {
            binding.trendTitle.setText("Spending trend");
            addEmptySectionLabel(binding.trendContainer, "No expense trend points in this timeframe.");
        }

        binding.insightsBody.setText(formatInsights(data.getInsights()));
    }

    private void addEmptySectionLabel(android.widget.LinearLayout container, String text) {
        android.widget.TextView tv = new android.widget.TextView(requireContext());
        tv.setText(text);
        tv.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ps_muted));
        tv.setTextSize(13f);
        container.addView(tv);
    }

    private static String formatInsights(@Nullable AnalyticsInsights insights) {
        if (insights == null) {
            return "No insights available for this timeframe.";
        }
        StringBuilder sb = new StringBuilder();
        if (insights.getTopCategory() != null) {
            AnalyticsInsights.TopCategory top = insights.getTopCategory();
            sb.append(String.format(
                    Locale.ROOT,
                    "Top category: %s (%s · %.1f%%)\n",
                    top.getCategoryName(),
                    MoneyFormat.formatPaise(top.getAmountPaise()),
                    top.getPercent()
            ));
        }
        if (insights.getLargestExpense() != null) {
            AnalyticsInsights.LargestExpense largest = insights.getLargestExpense();
            String merchant = largest.getMerchant() != null ? largest.getMerchant() : "Expense";
            sb.append("Largest expense: ")
                    .append(merchant)
                    .append(" — ")
                    .append(MoneyFormat.formatPaise(largest.getAmountPaise()));
            if (largest.getTxDate() != null) {
                sb.append(" (").append(largest.getTxDate()).append(")");
            }
            sb.append('\n');
        }
        sb.append("Average daily spend: ")
                .append(MoneyFormat.formatPaise(insights.getAverageDailySpendPaise()))
                .append(" across ")
                .append(insights.getActiveSpendingDays())
                .append(" active days");
        if (insights.getMonthOverMonth() != null) {
            AnalyticsInsights.MonthOverMonth mom = insights.getMonthOverMonth();
            String deltaPct = mom.getDeltaPercent() != null
                    ? String.format(Locale.ROOT, "%+.1f%%", mom.getDeltaPercent())
                    : "—";
            sb.append('\n')
                    .append("Month-over-month: ")
                    .append(MoneyFormat.formatPaise(mom.getDeltaAmountPaise()))
                    .append(" (")
                    .append(deltaPct)
                    .append(')');
        }
        return sb.toString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
