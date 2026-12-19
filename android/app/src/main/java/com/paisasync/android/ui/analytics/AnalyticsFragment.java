package com.paisasync.android.ui.analytics;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.databinding.FragmentAnalyticsBinding;
import com.paisasync.android.databinding.ItemOverviewCategoryBinding;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.SpendingTrend;
import com.paisasync.android.ui.overview.SpendingDonutView;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Analytics screen displaying all six server-derived financial analytics views with Web parity. */
public class AnalyticsFragment extends Fragment {

    private static final String STATE_TIMEFRAME = "selected_analytics_timeframe";
    private static final String SPINNER_PLACEHOLDER = "All / preset";
    private static final DateTimeFormatter MONTH_OPTION_FORMAT =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    private FragmentAnalyticsBinding binding;
    private AnalyticsViewModel viewModel;
    private long lastSeenRestoreGen = -1L;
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

        PaisaSyncApp app = (PaisaSyncApp) requireActivity().getApplication();
        AnalyticsRepository repository = app.getAnalyticsRepository();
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

        if (lastSeenRestoreGen < 0L) {
            Long currentGen = app.getRestoreGeneration().getValue();
            lastSeenRestoreGen = currentGen != null ? currentGen : 0L;
        }
        app.getRestoreGeneration().observe(getViewLifecycleOwner(), gen -> {
            if (gen != null && gen > lastSeenRestoreGen) {
                lastSeenRestoreGen = gen;
                viewModel.refreshAll();
            }
        });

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
        List<String> reversed = months != null ? new ArrayList<>(months) : new ArrayList<>();
        Collections.reverse(reversed);
        spinnerMonths = reversed;
        if (spinnerMonths.isEmpty()) {
            binding.monthSpinner.setVisibility(View.GONE);
            return;
        }
        binding.monthSpinner.setVisibility(View.VISIBLE);
        List<String> labels = new ArrayList<>();
        labels.add(SPINNER_PLACEHOLDER);
        for (String monthKey : spinnerMonths) {
            labels.add(formatMonthOption(monthKey));
        }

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
        bindOverviewKpis(data.getOverview());
        bindMonthlyChart(data);
        bindSpendingTrend(data.getTrend());
        bindCategoryBreakdown(data.getCategories());
        bindInsights(data.getInsights());
    }

    private void bindOverviewKpis(@Nullable FinancialOverview ov) {
        if (ov == null) {
            binding.kpiIncome.setText("—");
            binding.kpiExpenses.setText("—");
            binding.kpiSavings.setText("—");
            binding.kpiSavings.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_faint));
            binding.kpiSavingsRate.setText("—");
            binding.kpiSavingsRate.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_faint));
            binding.kpiTxCount.setText("0 transactions");
            return;
        }
        binding.kpiIncome.setText(MoneyFormat.formatPaise(ov.getIncomePaise()));
        binding.kpiExpenses.setText(MoneyFormat.formatPaise(ov.getExpensesPaise()));

        long savings = ov.getSavingsPaise();
        binding.kpiSavings.setText(
                savings < 0
                        ? "−" + MoneyFormat.formatPaise(Math.abs(savings))
                        : MoneyFormat.formatPaise(savings)
        );
        binding.kpiSavings.setTextColor(ContextCompat.getColor(
                requireContext(),
                savings >= 0 ? R.color.ps_pos : R.color.ps_neg
        ));

        Double rate = ov.getSavingsRate();
        if (rate == null || !Double.isFinite(rate)) {
            binding.kpiSavingsRate.setText("—");
            binding.kpiSavingsRate.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_faint));
        } else {
            binding.kpiSavingsRate.setText(String.format(Locale.US, "%.1f%%", rate));
            binding.kpiSavingsRate.setTextColor(ContextCompat.getColor(
                    requireContext(),
                    rate >= 0 ? R.color.ps_accent : R.color.ps_neg
            ));
        }

        long count = ov.getTransactionCount();
        binding.kpiTxCount.setText(count + (count == 1 ? " transaction" : " transactions"));
    }

    private void bindMonthlyChart(AnalyticsViewModel.AnalyticsData data) {
        if (data.getMonthly().isEmpty()) {
            binding.monthlyEmptyText.setVisibility(View.VISIBLE);
            binding.monthlyCashFlowChart.setVisibility(View.GONE);
        } else {
            binding.monthlyEmptyText.setVisibility(View.GONE);
            binding.monthlyCashFlowChart.setVisibility(View.VISIBLE);
            binding.monthlyCashFlowChart.setData(data.getMonthly(), 12);
        }
    }

    private void bindSpendingTrend(@Nullable SpendingTrend trend) {
        if (trend == null || trend.getPoints().isEmpty()) {
            binding.trendEmptyText.setVisibility(View.VISIBLE);
            binding.spendingTrendChart.setVisibility(View.GONE);
            binding.trendGranularityPill.setVisibility(View.GONE);
            binding.trendSubtitle.setText("Expense movement");
            return;
        }
        binding.trendEmptyText.setVisibility(View.GONE);
        binding.spendingTrendChart.setVisibility(View.VISIBLE);
        binding.trendGranularityPill.setVisibility(View.VISIBLE);
        String granularity = trend.getGranularity() != null ? trend.getGranularity() : "monthly";
        boolean isDaily = "daily".equalsIgnoreCase(granularity);
        binding.trendGranularityPill.setText(isDaily ? "Daily" : "Monthly");
        binding.trendSubtitle.setText(isDaily ? "Daily expense movement" : "Monthly expense movement");
        binding.spendingTrendChart.setData(trend.getPoints());
    }

    private void bindCategoryBreakdown(List<CategoryExpense> categories) {
        binding.categoriesContainer.removeAllViews();
        if (categories == null || categories.isEmpty()) {
            binding.categoriesEmptyText.setVisibility(View.VISIBLE);
            binding.categoriesContent.setVisibility(View.GONE);
            return;
        }
        binding.categoriesEmptyText.setVisibility(View.GONE);
        binding.categoriesContent.setVisibility(View.VISIBLE);
        binding.analyticsDonut.setData(categories);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < categories.size(); i++) {
            CategoryExpense cat = categories.get(i);
            ItemOverviewCategoryBinding row =
                    ItemOverviewCategoryBinding.inflate(inflater, binding.categoriesContainer, false);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(SpendingDonutView.SLICE_COLORS[i % SpendingDonutView.SLICE_COLORS.length]);
            row.vDot.setBackground(dot);
            row.tvCategoryName.setText(cat.getCategoryName());
            row.tvCategoryAmount.setText(MoneyFormat.formatPaise(cat.getAmountPaise()));
            row.tvCategoryPercent.setText(String.format(Locale.US, "%.1f%%", cat.getPercent()));
            binding.categoriesContainer.addView(row.getRoot());
        }
    }

    private void bindInsights(@Nullable AnalyticsInsights insights) {
        if (insights == null) {
            binding.insightsEmptyText.setVisibility(View.VISIBLE);
            binding.insightsContent.setVisibility(View.GONE);
            return;
        }
        binding.insightsEmptyText.setVisibility(View.GONE);
        binding.insightsContent.setVisibility(View.VISIBLE);

        AnalyticsInsights.TopCategory top = insights.getTopCategory();
        if (top != null) {
            binding.insightTopCategoryValue.setText(top.getCategoryName());
            binding.insightTopCategoryMeta.setText(
                    MoneyFormat.formatPaise(top.getAmountPaise())
                            + String.format(Locale.US, " · %.1f%%", top.getPercent())
            );
        } else {
            binding.insightTopCategoryValue.setText("—");
            binding.insightTopCategoryMeta.setText("");
        }

        AnalyticsInsights.LargestExpense largest = insights.getLargestExpense();
        if (largest != null) {
            String merchant = largest.getMerchant() != null && !largest.getMerchant().trim().isEmpty()
                    ? largest.getMerchant().trim()
                    : "Expense";
            String label = largest.getTxDate() != null
                    ? merchant + " (" + largest.getTxDate() + ")"
                    : merchant;
            binding.insightLargestExpenseValue.setText(label);
            binding.insightLargestExpenseMeta.setText(MoneyFormat.formatPaise(largest.getAmountPaise()));
        } else {
            binding.insightLargestExpenseValue.setText("—");
            binding.insightLargestExpenseMeta.setText("");
        }

        long days = insights.getActiveSpendingDays();
        binding.insightAvgDailyValue.setText(MoneyFormat.formatPaise(insights.getAverageDailySpendPaise()));
        binding.insightAvgDailyMeta.setText("Across " + days + (days == 1 ? " active day" : " active days"));

        AnalyticsInsights.MonthOverMonth mom = insights.getMonthOverMonth();
        if (mom != null) {
            binding.dividerMom.setVisibility(View.VISIBLE);
            binding.rowMonthOverMonth.setVisibility(View.VISIBLE);
            long delta = mom.getDeltaAmountPaise();
            binding.insightMomValue.setText(
                    delta < 0
                            ? "−" + MoneyFormat.formatPaise(Math.abs(delta))
                            : (delta > 0 ? "+" + MoneyFormat.formatPaise(delta) : MoneyFormat.formatPaise(0L))
            );
            Double deltaPct = mom.getDeltaPercent();
            binding.insightMomMeta.setText(
                    deltaPct != null && Double.isFinite(deltaPct)
                            ? String.format(Locale.US, "%+.1f%% vs previous month", deltaPct)
                            : "—"
            );
        } else {
            binding.dividerMom.setVisibility(View.GONE);
            binding.rowMonthOverMonth.setVisibility(View.GONE);
        }
    }

    static String formatMonthOption(@Nullable String monthKey) {
        if (monthKey == null || monthKey.trim().isEmpty()) {
            return "";
        }
        try {
            return YearMonth.parse(monthKey.trim()).format(MONTH_OPTION_FORMAT);
        } catch (Exception ex) {
            return monthKey;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
