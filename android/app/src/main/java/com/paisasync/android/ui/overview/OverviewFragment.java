package com.paisasync.android.ui.overview;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.TransactionRepository;
import com.paisasync.android.databinding.FragmentOverviewBinding;
import com.paisasync.android.databinding.ItemOverviewAccountBinding;
import com.paisasync.android.databinding.ItemOverviewBudgetBinding;
import com.paisasync.android.databinding.ItemOverviewCategoryBinding;
import com.paisasync.android.databinding.ItemOverviewTransactionBinding;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.Transaction;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Overview dashboard mirroring Web DashboardPage order, period selector, charts, and summaries. */
public class OverviewFragment extends Fragment {

    private static final String KEY_SELECTED_PERIOD = "overview_selected_period";
    private static final String KEY_BALANCE_HIDDEN = "overview_balance_hidden";
    private static final DateTimeFormatter PERIOD_LABEL_FORMAT =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private FragmentOverviewBinding binding;
    private OverviewViewModel viewModel;
    private long lastSeenRestoreGen = -1L;

    private final Map<String, String> categoryNameById = new HashMap<>();
    private final Map<String, String> accountNameById = new HashMap<>();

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
        TransactionRepository transactionRepo = app.getTransactionRepository();
        BudgetRepository budgetRepo = app.getBudgetRepository();
        CategoryRepository categoryRepo = app.getCategoryRepository();

        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new OverviewViewModel(
                        accountRepo,
                        analyticsRepo,
                        transactionRepo,
                        budgetRepo,
                        categoryRepo
                );
            }
        }).get(OverviewViewModel.class);

        if (savedInstanceState != null && !viewModel.hasLoadedAnyState()) {
            String savedPeriod = savedInstanceState.getString(KEY_SELECTED_PERIOD);
            boolean savedHidden = savedInstanceState.getBoolean(KEY_BALANCE_HIDDEN, false);
            viewModel.restoreStateWithoutReload(savedPeriod, savedHidden);
        }

        binding.tvGreeting.setText(getGreetingForHour(LocalTime.now().getHour()));

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.loadAll());
        binding.btnPeriodPrev.setOnClickListener(v -> viewModel.shiftPeriod(-1));
        binding.btnPeriodNext.setOnClickListener(v -> viewModel.shiftPeriod(1));
        binding.tvPeriodLabel.setOnClickListener(v -> showPeriodPickerDialog());
        binding.btnToggleBalance.setOnClickListener(v -> viewModel.toggleBalanceHidden());

        binding.btnHeroRetry.setOnClickListener(v -> viewModel.retryAccounts());
        binding.btnAccountsRetry.setOnClickListener(v -> viewModel.retryAccounts());
        binding.btnKpiRetry.setOnClickListener(v -> viewModel.retryOverview());
        binding.btnCashFlowRetry.setOnClickListener(v -> viewModel.retryCashFlow());
        binding.btnCategoriesRetry.setOnClickListener(v -> viewModel.retryCategories());
        binding.btnRecentTxRetry.setOnClickListener(v -> viewModel.retryRecentTransactions());
        binding.btnBudgetsRetry.setOnClickListener(v -> viewModel.retryBudgets());

        binding.btnViewAllTransactions.setOnClickListener(v -> navigateToTab(R.id.transactionsFragment));
        binding.btnViewAllAccounts.setOnClickListener(v -> navigateToTab(R.id.accountsFragment));
        binding.btnViewAllBudgets.setOnClickListener(v -> navigateToTab(R.id.budgetsFragment));

        observeViewModel();

        if (lastSeenRestoreGen < 0L) {
            Long currentGen = app.getRestoreGeneration().getValue();
            lastSeenRestoreGen = currentGen != null ? currentGen : 0L;
        }
        app.getRestoreGeneration().observe(getViewLifecycleOwner(), gen -> {
            if (gen != null && gen > lastSeenRestoreGen) {
                lastSeenRestoreGen = gen;
                viewModel.loadAll();
            }
        });

        if (!viewModel.hasLoadedAnyState()) {
            viewModel.loadAll();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (viewModel != null) {
            outState.putString(KEY_SELECTED_PERIOD, viewModel.getSelectedPeriod().getValue());
            Boolean hidden = viewModel.getBalanceHidden().getValue();
            outState.putBoolean(KEY_BALANCE_HIDDEN, Boolean.TRUE.equals(hidden));
        }
    }

    private void observeViewModel() {
        viewModel.getSelectedPeriod().observe(getViewLifecycleOwner(), period -> updatePeriodControls());
        viewModel.getAvailableMonths().observe(getViewLifecycleOwner(), months -> updatePeriodControls());

        viewModel.getBalanceHidden().observe(getViewLifecycleOwner(), hidden -> {
            updateBalanceToggleUi(Boolean.TRUE.equals(hidden));
            renderAccountsSection(viewModel.getAccountsState().getValue());
            renderOverviewSection(viewModel.getOverviewState().getValue());
        });

        viewModel.getCategoriesCatalog().observe(getViewLifecycleOwner(), categories -> {
            categoryNameById.clear();
            if (categories != null) {
                for (Category c : categories) {
                    categoryNameById.put(c.getId(), c.getName());
                }
            }
            renderRecentTxSection(viewModel.getRecentTxState().getValue());
            renderBudgetsSection(viewModel.getBudgetsState().getValue());
        });

        viewModel.getAccountsState().observe(getViewLifecycleOwner(), state -> {
            renderAccountsSection(state);
            renderRecentTxSection(viewModel.getRecentTxState().getValue());
            updateSwipeRefreshState();
        });
        viewModel.getOverviewState().observe(getViewLifecycleOwner(), state -> {
            renderOverviewSection(state);
            updateSwipeRefreshState();
        });
        viewModel.getCashFlowState().observe(getViewLifecycleOwner(), state -> {
            renderCashFlowSection(state);
            updateSwipeRefreshState();
        });
        viewModel.getCategoriesState().observe(getViewLifecycleOwner(), state -> {
            renderCategoriesSection(state);
            updateSwipeRefreshState();
        });
        viewModel.getRecentTxState().observe(getViewLifecycleOwner(), state -> {
            renderRecentTxSection(state);
            updateSwipeRefreshState();
        });
        viewModel.getBudgetsState().observe(getViewLifecycleOwner(), state -> {
            renderBudgetsSection(state);
            updateSwipeRefreshState();
        });
    }

    private void updateSwipeRefreshState() {
        if (binding == null) {
            return;
        }
        boolean anyLoading = isLoading(viewModel.getAccountsState().getValue())
                || isLoading(viewModel.getOverviewState().getValue())
                || isLoading(viewModel.getCashFlowState().getValue())
                || isLoading(viewModel.getCategoriesState().getValue())
                || isLoading(viewModel.getRecentTxState().getValue())
                || isLoading(viewModel.getBudgetsState().getValue());
        if (!anyLoading) {
            binding.swipeRefresh.setRefreshing(false);
        }
    }

    private static boolean isLoading(@Nullable UiState<?> state) {
        return state != null && state.getStatus() == UiState.Status.LOADING;
    }

    private void updatePeriodControls() {
        if (binding == null) {
            return;
        }
        String period = viewModel.getSelectedPeriod().getValue();
        List<String> months = viewModel.getAvailableMonths().getValue();
        binding.tvPeriodLabel.setText(formatPeriodLabel(period));

        int idx = (months != null && period != null) ? months.indexOf(period) : -1;
        boolean hasPrev = idx > 0;
        boolean hasNext = months != null && idx >= 0 && idx < months.size() - 1;
        binding.btnPeriodPrev.setEnabled(hasPrev);
        binding.btnPeriodPrev.setAlpha(hasPrev ? 1f : 0.35f);
        binding.btnPeriodNext.setEnabled(hasNext);
        binding.btnPeriodNext.setAlpha(hasNext ? 1f : 0.35f);
    }

    private void showPeriodPickerDialog() {
        List<String> months = viewModel.getAvailableMonths().getValue();
        if (months == null || months.isEmpty()) {
            return;
        }
        List<String> reversed = new ArrayList<>(months);
        Collections.reverse(reversed);
        String[] labels = new String[reversed.size()];
        String currentSelected = viewModel.getSelectedPeriod().getValue();
        int checkedItem = -1;
        for (int i = 0; i < reversed.size(); i++) {
            String m = reversed.get(i);
            labels[i] = formatPeriodLabel(m);
            if (m.equals(currentSelected)) {
                checkedItem = i;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Select period")
                .setSingleChoiceItems(labels, checkedItem, (dialog, which) -> {
                    viewModel.selectPeriod(reversed.get(which));
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String formatPeriodLabel(@Nullable String period) {
        if (period == null || period.trim().isEmpty()) {
            return "This month";
        }
        if (period.equals(viewModel.getCurrentMonth())) {
            return "This month";
        }
        try {
            return YearMonth.parse(period).format(PERIOD_LABEL_FORMAT);
        } catch (Exception ex) {
            return period;
        }
    }

    private void updateBalanceToggleUi(boolean hidden) {
        if (binding == null) {
            return;
        }
        binding.ivToggleBalance.setImageResource(hidden ? R.drawable.ic_eye : R.drawable.ic_eye_off);
        binding.tvToggleBalance.setText(hidden ? "Show" : "Hide");
    }

    private boolean isBalanceHidden() {
        return Boolean.TRUE.equals(viewModel.getBalanceHidden().getValue());
    }

    private void renderAccountsSection(@Nullable UiState<OverviewViewModel.AccountsData> state) {
        if (binding == null || state == null) {
            return;
        }
        boolean hidden = isBalanceHidden();
        switch (state.getStatus()) {
            case LOADING:
                binding.pbHero.setVisibility(View.VISIBLE);
                binding.llHeroContent.setVisibility(View.GONE);
                binding.llHeroError.setVisibility(View.GONE);
                binding.pbAccountsSummary.setVisibility(View.VISIBLE);
                binding.tvAccountsEmpty.setVisibility(View.GONE);
                binding.llAccountsError.setVisibility(View.GONE);
                binding.llAccountsSummary.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.pbHero.setVisibility(View.GONE);
                binding.llHeroContent.setVisibility(View.GONE);
                binding.llHeroError.setVisibility(View.VISIBLE);
                binding.tvHeroError.setText(state.getErrorMessage());
                binding.pbAccountsSummary.setVisibility(View.GONE);
                binding.tvAccountsEmpty.setVisibility(View.GONE);
                binding.llAccountsError.setVisibility(View.VISIBLE);
                binding.tvAccountsError.setText(state.getErrorMessage());
                binding.llAccountsSummary.setVisibility(View.GONE);
                break;
            case EMPTY:
                accountNameById.clear();
                binding.pbHero.setVisibility(View.GONE);
                binding.llHeroContent.setVisibility(View.VISIBLE);
                binding.llHeroError.setVisibility(View.GONE);
                binding.tvHeroBalance.setText(hidden ? "₹ ••••••" : MoneyFormat.formatPaise(0L));
                binding.tvHeroAccountCount.setText("0 accounts");
                binding.pbAccountsSummary.setVisibility(View.GONE);
                binding.tvAccountsEmpty.setVisibility(View.VISIBLE);
                binding.llAccountsError.setVisibility(View.GONE);
                binding.llAccountsSummary.setVisibility(View.GONE);
                break;
            case SUCCESS:
                OverviewViewModel.AccountsData data = state.getData();
                accountNameById.clear();
                for (Account a : data.getAccounts()) {
                    accountNameById.put(a.getId(), a.getName());
                }
                binding.pbHero.setVisibility(View.GONE);
                binding.llHeroContent.setVisibility(View.VISIBLE);
                binding.llHeroError.setVisibility(View.GONE);
                if (data.isTotalBalanceOverflow() || data.getTotalBalancePaise() == null) {
                    binding.tvHeroBalance.setText("Unavailable");
                } else {
                    binding.tvHeroBalance.setText(
                            hidden ? "₹ ••••••" : MoneyFormat.formatPaise(data.getTotalBalancePaise())
                    );
                }
                int count = data.getAccounts().size();
                binding.tvHeroAccountCount.setText(count + (count == 1 ? " account" : " accounts"));

                binding.pbAccountsSummary.setVisibility(View.GONE);
                binding.tvAccountsEmpty.setVisibility(View.GONE);
                binding.llAccountsError.setVisibility(View.GONE);
                binding.llAccountsSummary.setVisibility(View.VISIBLE);
                binding.llAccountsSummary.removeAllViews();
                LayoutInflater inflater = LayoutInflater.from(requireContext());
                for (Account account : data.getAccounts()) {
                    ItemOverviewAccountBinding row =
                            ItemOverviewAccountBinding.inflate(inflater, binding.llAccountsSummary, false);
                    row.tvAccountName.setText(account.getName());
                    row.tvAccountMeta.setText(String.format(
                            Locale.ENGLISH,
                            "%s · %d tx",
                            formatAccountType(account.getType()),
                            account.getTransactionCount()
                    ));
                    row.tvAccountBalance.setText(
                            hidden ? "₹ •••••" : MoneyFormat.formatPaise(account.getBalancePaise())
                    );
                    binding.llAccountsSummary.addView(row.getRoot());
                }
                break;
        }
    }

    private void renderOverviewSection(@Nullable UiState<FinancialOverview> state) {
        if (binding == null || state == null) {
            return;
        }
        boolean hidden = isBalanceHidden();
        switch (state.getStatus()) {
            case LOADING:
                binding.pbKpi.setVisibility(View.VISIBLE);
                binding.llKpiContent.setVisibility(View.GONE);
                binding.llKpiError.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.pbKpi.setVisibility(View.GONE);
                binding.llKpiContent.setVisibility(View.GONE);
                binding.llKpiError.setVisibility(View.VISIBLE);
                binding.tvKpiError.setText(state.getErrorMessage());
                break;
            case EMPTY:
                binding.pbKpi.setVisibility(View.GONE);
                binding.llKpiContent.setVisibility(View.VISIBLE);
                binding.llKpiError.setVisibility(View.GONE);
                binding.tvKpiIncome.setText(hidden ? "₹ •••••" : MoneyFormat.formatPaise(0L));
                binding.tvKpiExpenses.setText(hidden ? "₹ •••••" : MoneyFormat.formatPaise(0L));
                binding.tvKpiSavings.setText(hidden ? "₹ •••••" : MoneyFormat.formatPaise(0L));
                binding.tvKpiSavingsRate.setVisibility(View.GONE);
                break;
            case SUCCESS:
                FinancialOverview overview = state.getData();
                binding.pbKpi.setVisibility(View.GONE);
                binding.llKpiContent.setVisibility(View.VISIBLE);
                binding.llKpiError.setVisibility(View.GONE);
                binding.tvKpiIncome.setText(hidden ? "₹ •••••" : MoneyFormat.formatPaise(overview.getIncomePaise()));
                binding.tvKpiExpenses.setText(hidden ? "₹ •••••" : MoneyFormat.formatPaise(overview.getExpensesPaise()));
                binding.tvKpiSavings.setText(hidden ? "₹ •••••" : MoneyFormat.formatPaise(overview.getSavingsPaise()));
                binding.tvKpiSavings.setTextColor(ContextCompat.getColor(
                        requireContext(),
                        overview.getSavingsPaise() >= 0 ? R.color.ps_pos : R.color.ps_neg
                ));
                if (overview.getSavingsRate() != null && !hidden) {
                    binding.tvKpiSavingsRate.setVisibility(View.VISIBLE);
                    binding.tvKpiSavingsRate.setText(
                            String.format(Locale.US, "%.1f%% of income", overview.getSavingsRate())
                    );
                } else {
                    binding.tvKpiSavingsRate.setVisibility(View.GONE);
                }
                break;
        }
    }

    private void renderCashFlowSection(@Nullable UiState<List<MonthlyComparison>> state) {
        if (binding == null || state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.pbCashFlow.setVisibility(View.VISIBLE);
                binding.tvCashFlowEmpty.setVisibility(View.GONE);
                binding.llCashFlowError.setVisibility(View.GONE);
                binding.cashFlowChart.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.pbCashFlow.setVisibility(View.GONE);
                binding.tvCashFlowEmpty.setVisibility(View.GONE);
                binding.llCashFlowError.setVisibility(View.VISIBLE);
                binding.tvCashFlowError.setText(state.getErrorMessage());
                binding.cashFlowChart.setVisibility(View.GONE);
                break;
            case EMPTY:
                binding.pbCashFlow.setVisibility(View.GONE);
                binding.tvCashFlowEmpty.setVisibility(View.VISIBLE);
                binding.llCashFlowError.setVisibility(View.GONE);
                binding.cashFlowChart.setVisibility(View.GONE);
                break;
            case SUCCESS:
                binding.pbCashFlow.setVisibility(View.GONE);
                binding.tvCashFlowEmpty.setVisibility(View.GONE);
                binding.llCashFlowError.setVisibility(View.GONE);
                binding.cashFlowChart.setVisibility(View.VISIBLE);
                binding.cashFlowChart.setData(state.getData());
                break;
        }
    }

    private void renderCategoriesSection(@Nullable UiState<List<CategoryExpense>> state) {
        if (binding == null || state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.pbCategories.setVisibility(View.VISIBLE);
                binding.tvCategoriesEmpty.setVisibility(View.GONE);
                binding.llCategoriesError.setVisibility(View.GONE);
                binding.llCategoriesContent.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.pbCategories.setVisibility(View.GONE);
                binding.tvCategoriesEmpty.setVisibility(View.GONE);
                binding.llCategoriesError.setVisibility(View.VISIBLE);
                binding.tvCategoriesError.setText(state.getErrorMessage());
                binding.llCategoriesContent.setVisibility(View.GONE);
                break;
            case EMPTY:
                binding.pbCategories.setVisibility(View.GONE);
                binding.tvCategoriesEmpty.setVisibility(View.VISIBLE);
                binding.llCategoriesError.setVisibility(View.GONE);
                binding.llCategoriesContent.setVisibility(View.GONE);
                break;
            case SUCCESS:
                List<CategoryExpense> list = state.getData();
                binding.pbCategories.setVisibility(View.GONE);
                binding.tvCategoriesEmpty.setVisibility(View.GONE);
                binding.llCategoriesError.setVisibility(View.GONE);
                binding.llCategoriesContent.setVisibility(View.VISIBLE);
                binding.spendingDonut.setData(list);
                binding.llCategoryLegend.removeAllViews();
                LayoutInflater inflater = LayoutInflater.from(requireContext());
                for (int i = 0; i < list.size(); i++) {
                    CategoryExpense item = list.get(i);
                    ItemOverviewCategoryBinding row =
                            ItemOverviewCategoryBinding.inflate(inflater, binding.llCategoryLegend, false);
                    GradientDrawable dot = new GradientDrawable();
                    dot.setShape(GradientDrawable.OVAL);
                    dot.setColor(SpendingDonutView.SLICE_COLORS[i % SpendingDonutView.SLICE_COLORS.length]);
                    row.vDot.setBackground(dot);
                    row.tvCategoryName.setText(item.getCategoryName());
                    row.tvCategoryAmount.setText(MoneyFormat.formatPaise(item.getAmountPaise()));
                    row.tvCategoryPercent.setText(String.format(Locale.US, "%.1f%%", item.getPercent()));
                    binding.llCategoryLegend.addView(row.getRoot());
                }
                break;
        }
    }

    private void renderRecentTxSection(@Nullable UiState<List<Transaction>> state) {
        if (binding == null || state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.pbRecentTx.setVisibility(View.VISIBLE);
                binding.tvRecentTxEmpty.setVisibility(View.GONE);
                binding.llRecentTxError.setVisibility(View.GONE);
                binding.llRecentTransactions.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.pbRecentTx.setVisibility(View.GONE);
                binding.tvRecentTxEmpty.setVisibility(View.GONE);
                binding.llRecentTxError.setVisibility(View.VISIBLE);
                binding.tvRecentTxError.setText(state.getErrorMessage());
                binding.llRecentTransactions.setVisibility(View.GONE);
                break;
            case EMPTY:
                binding.pbRecentTx.setVisibility(View.GONE);
                binding.tvRecentTxEmpty.setVisibility(View.VISIBLE);
                binding.llRecentTxError.setVisibility(View.GONE);
                binding.llRecentTransactions.setVisibility(View.GONE);
                break;
            case SUCCESS:
                binding.pbRecentTx.setVisibility(View.GONE);
                binding.tvRecentTxEmpty.setVisibility(View.GONE);
                binding.llRecentTxError.setVisibility(View.GONE);
                binding.llRecentTransactions.setVisibility(View.VISIBLE);
                binding.llRecentTransactions.removeAllViews();
                LayoutInflater inflater = LayoutInflater.from(requireContext());
                for (Transaction tx : state.getData()) {
                    ItemOverviewTransactionBinding row =
                            ItemOverviewTransactionBinding.inflate(inflater, binding.llRecentTransactions, false);
                    row.tvTxTitle.setText(resolveTransactionTitle(tx));
                    row.tvTxSubtitle.setText(resolveTransactionSubtitle(tx));

                    String formatted = MoneyFormat.formatPaise(tx.getAmountPaise());
                    if (Transaction.INCOME.equals(tx.getClassification())
                            || Transaction.LOAN_RECEIVED.equals(tx.getClassification())) {
                        row.tvTxAmount.setText("+" + formatted);
                        row.tvTxAmount.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_pos));
                    } else if (Transaction.TRANSFER.equals(tx.getClassification())) {
                        row.tvTxAmount.setText(formatted);
                        row.tvTxAmount.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_info));
                    } else {
                        row.tvTxAmount.setText("-" + formatted);
                        row.tvTxAmount.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_neg));
                    }
                    binding.llRecentTransactions.addView(row.getRoot());
                }
                break;
        }
    }

    private void renderBudgetsSection(@Nullable UiState<BudgetList> state) {
        if (binding == null || state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.pbBudgets.setVisibility(View.VISIBLE);
                binding.tvBudgetsEmpty.setVisibility(View.GONE);
                binding.llBudgetsError.setVisibility(View.GONE);
                binding.llBudgetsSummary.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.pbBudgets.setVisibility(View.GONE);
                binding.tvBudgetsEmpty.setVisibility(View.GONE);
                binding.llBudgetsError.setVisibility(View.VISIBLE);
                binding.tvBudgetsError.setText(state.getErrorMessage());
                binding.llBudgetsSummary.setVisibility(View.GONE);
                break;
            case EMPTY:
                binding.pbBudgets.setVisibility(View.GONE);
                binding.tvBudgetsEmpty.setVisibility(View.VISIBLE);
                binding.llBudgetsError.setVisibility(View.GONE);
                binding.llBudgetsSummary.setVisibility(View.GONE);
                break;
            case SUCCESS:
                BudgetList budgetList = state.getData();
                binding.pbBudgets.setVisibility(View.GONE);
                binding.tvBudgetsEmpty.setVisibility(View.GONE);
                binding.llBudgetsError.setVisibility(View.GONE);
                binding.llBudgetsSummary.setVisibility(View.VISIBLE);
                binding.llBudgetsSummary.removeAllViews();
                LayoutInflater inflater = LayoutInflater.from(requireContext());
                for (Budget budget : budgetList.getItems()) {
                    ItemOverviewBudgetBinding row =
                            ItemOverviewBudgetBinding.inflate(inflater, binding.llBudgetsSummary, false);
                    String catName = categoryNameById.get(budget.getCategoryId());
                    row.tvBudgetCategory.setText(catName != null ? catName : "Category");
                    row.tvBudgetAmounts.setText(
                            MoneyFormat.formatPaise(budget.getSpentPaise())
                                    + " / "
                                    + MoneyFormat.formatPaise(budget.getLimitPaise())
                    );
                    int progress = Math.min(100, Math.max(0, (int) Math.round(budget.getPercentUsed())));
                    row.pbBudgetProgress.setProgress(progress);
                    int tintRes = R.color.ps_pos;
                    if (Budget.STATUS_EXCEEDED.equals(budget.getStatus())) {
                        tintRes = R.color.ps_neg;
                    } else if (Budget.STATUS_WARNING.equals(budget.getStatus())) {
                        tintRes = R.color.ps_warn;
                    }
                    row.pbBudgetProgress.setProgressTintList(
                            ColorStateList.valueOf(ContextCompat.getColor(requireContext(), tintRes))
                    );
                    binding.llBudgetsSummary.addView(row.getRoot());
                }
                break;
        }
    }

    private String resolveTransactionTitle(Transaction tx) {
        if (tx.getMerchant() != null && !tx.getMerchant().trim().isEmpty()) {
            return tx.getMerchant().trim();
        }
        if (Transaction.TRANSFER.equals(tx.getClassification())) {
            return "Account transfer";
        }
        if (Transaction.LOAN_RECEIVED.equals(tx.getClassification())) {
            return "Loan received";
        }
        String catName = tx.getCategoryId() != null ? categoryNameById.get(tx.getCategoryId()) : null;
        return catName != null ? catName : "Transaction";
    }

    private String resolveTransactionSubtitle(Transaction tx) {
        String date = tx.getTxDate() != null ? tx.getTxDate() : "";
        if (Transaction.TRANSFER.equals(tx.getClassification())) {
            String from = tx.getFromAccountId() != null ? accountNameById.get(tx.getFromAccountId()) : null;
            String to = tx.getToAccountId() != null ? accountNameById.get(tx.getToAccountId()) : null;
            String route = (from != null ? from : "Account") + " → " + (to != null ? to : "Account");
            return date.isEmpty() ? route : route + " · " + date;
        }
        String accName = tx.getAccountId() != null ? accountNameById.get(tx.getAccountId()) : null;
        if (Transaction.LOAN_RECEIVED.equals(tx.getClassification())) {
            String label = accName != null ? "Loan · " + accName : "Loan received";
            return date.isEmpty() ? label : label + " · " + date;
        }
        String catName = tx.getCategoryId() != null ? categoryNameById.get(tx.getCategoryId()) : null;
        StringBuilder sb = new StringBuilder();
        if (catName != null) {
            sb.append(catName);
        }
        if (accName != null) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(accName);
        }
        if (!date.isEmpty()) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(date);
        }
        return sb.toString();
    }

    private static String formatAccountType(@Nullable String type) {
        if (type == null || type.trim().isEmpty()) {
            return "Account";
        }
        String lower = type.trim().toLowerCase(Locale.ENGLISH);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static String getGreetingForHour(int hour) {
        if (hour < 5) {
            return "Good night";
        }
        if (hour < 12) {
            return "Good morning";
        }
        if (hour < 17) {
            return "Good afternoon";
        }
        if (hour < 21) {
            return "Good evening";
        }
        return "Good night";
    }

    private void navigateToTab(int menuItemId) {
        BottomNavigationView bottomNav = requireActivity().findViewById(R.id.bottomNav);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(menuItemId);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
