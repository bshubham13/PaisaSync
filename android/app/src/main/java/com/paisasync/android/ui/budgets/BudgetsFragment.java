package com.paisasync.android.ui.budgets;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.mapper.TransactionMapper;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.databinding.DialogBudgetFormBinding;
import com.paisasync.android.databinding.FragmentBudgetsBinding;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.BudgetSummary;
import com.paisasync.android.domain.model.Category;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Monthly expense budgets screen displaying server-derived spending progress and summary. */
public class BudgetsFragment extends Fragment {

    private static final String STATE_MONTH = "selected_budget_month";
    private static final DateTimeFormatter MONTH_DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    private FragmentBudgetsBinding binding;
    private BudgetsViewModel viewModel;
    private BudgetsAdapter adapter;
    private long lastSeenRestoreGen = -1L;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentBudgetsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        PaisaSyncApp app = (PaisaSyncApp) requireActivity().getApplication();
        BudgetRepository budgetRepo = app.getBudgetRepository();
        CategoryRepository categoryRepo = app.getCategoryRepository();

        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new BudgetsViewModel(budgetRepo, categoryRepo);
            }
        }).get(BudgetsViewModel.class);

        if (savedInstanceState != null && viewModel.getState().getValue() == null) {
            viewModel.restoreMonthWithoutReload(savedInstanceState.getString(STATE_MONTH, null));
        }

        adapter = new BudgetsAdapter(new BudgetsAdapter.BudgetActionListener() {
            @Override
            public void onEditBudget(Budget budget) {
                showBudgetDialog(budget);
            }

            @Override
            public void onDeleteBudget(Budget budget) {
                confirmDelete(budget);
            }
        });

        binding.budgetsRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.budgetsRecycler.setAdapter(adapter);

        binding.prevMonthBtn.setOnClickListener(v -> viewModel.shiftMonth(-1));
        binding.nextMonthBtn.setOnClickListener(v -> viewModel.shiftMonth(1));
        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.refreshAll());
        binding.retryButton.setOnClickListener(v -> viewModel.refreshAll());
        binding.addBudgetFab.setOnClickListener(v -> showBudgetDialog(null));

        viewModel.getSelectedMonth().observe(getViewLifecycleOwner(), month -> {
            if (binding != null && month != null) {
                String label = formatMonthLabel(month);
                binding.monthLabel.setText(label);
                binding.emptyTitle.setText("No budgets for " + label);
            }
        });
        viewModel.getCategories().observe(getViewLifecycleOwner(), cats -> adapter.updateCategories(cats));
        viewModel.getMutationInProgress().observe(getViewLifecycleOwner(), inFlight -> {
            if (binding != null) {
                binding.addBudgetFab.setEnabled(!Boolean.TRUE.equals(inFlight));
            }
        });
        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);
        viewModel.getMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && binding != null) {
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                viewModel.clearMessage();
            }
        });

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
            outState.putString(STATE_MONTH, viewModel.getCurrentMonth());
        }
    }

    private void renderState(UiState<BudgetList> state) {
        binding.swipeRefresh.setRefreshing(false);
        binding.loadingBar.setVisibility(View.GONE);
        binding.emptyView.setVisibility(View.GONE);
        binding.errorView.setVisibility(View.GONE);
        binding.summaryCard.setVisibility(View.GONE);

        if (state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.loadingBar.setVisibility(View.VISIBLE);
                break;
            case SUCCESS:
                BudgetList data = state.getData();
                if (data != null && data.getSummary() != null) {
                    bindSummary(data.getSummary());
                }
                binding.budgetsRecycler.setVisibility(View.VISIBLE);
                adapter.submitList(data != null ? data.getItems() : new ArrayList<>());
                break;
            case EMPTY:
                adapter.submitList(new ArrayList<>());
                binding.budgetsRecycler.setVisibility(View.GONE);
                binding.emptyView.setVisibility(View.VISIBLE);
                break;
            case ERROR:
                adapter.submitList(new ArrayList<>());
                binding.budgetsRecycler.setVisibility(View.GONE);
                binding.errorView.setVisibility(View.VISIBLE);
                binding.errorText.setText(state.getErrorMessage() != null
                        ? state.getErrorMessage()
                        : "Could not load budgets");
                break;
        }
    }

    private void bindSummary(BudgetSummary summary) {
        binding.summaryCard.setVisibility(View.VISIBLE);
        binding.summaryTotalBudgeted.setText(MoneyFormat.formatPaise(summary.getTotalLimitPaise()));
        binding.summarySpentSoFar.setText(MoneyFormat.formatPaise(summary.getTotalSpentPaise()));

        boolean over = summary.getTotalRemainingPaise() < 0;
        binding.summaryRemainingLabel.setText(over ? "OVERSPENT" : "REMAINING");
        binding.summaryRemainingValue.setText(
                MoneyFormat.formatPaise(Math.abs(summary.getTotalRemainingPaise()))
        );
        binding.summaryRemainingValue.setTextColor(ContextCompat.getColor(
                requireContext(),
                over ? R.color.ps_neg : R.color.ps_pos
        ));

        double pct = Double.isFinite(summary.getPercentUsed()) && summary.getPercentUsed() >= 0
                ? summary.getPercentUsed()
                : 0.0;
        int progress = (int) Math.max(0L, Math.min(100L, Math.round(pct)));
        binding.summaryProgressBar.setProgressCompat(progress, false);
        int barColorRes = pct > 100.0
                ? R.color.ps_neg
                : (pct >= 80.0 ? R.color.ps_warn : R.color.ps_pos);
        binding.summaryProgressBar.setIndicatorColor(
                ContextCompat.getColor(requireContext(), barColorRes)
        );
        binding.summaryPercentText.setText(
                String.format(Locale.US, "%.1f%% of monthly budget used", pct)
        );

        if (summary.getWarningCount() > 0) {
            binding.summaryWarningCount.setVisibility(View.VISIBLE);
            binding.summaryWarningCount.setText(summary.getWarningCount() + " near limit");
        } else {
            binding.summaryWarningCount.setVisibility(View.GONE);
        }

        if (summary.getExceededCount() > 0) {
            binding.summaryExceededCount.setVisibility(View.VISIBLE);
            binding.summaryExceededCount.setText(summary.getExceededCount() + " overspent");
        } else {
            binding.summaryExceededCount.setVisibility(View.GONE);
        }
    }

    static String formatMonthLabel(@Nullable String monthKey) {
        if (monthKey == null || monthKey.trim().isEmpty()) {
            return "";
        }
        try {
            return YearMonth.parse(monthKey.trim()).format(MONTH_DISPLAY_FORMAT);
        } catch (Exception ex) {
            return monthKey;
        }
    }

    private void showBudgetDialog(@Nullable Budget existing) {
        String existingCategoryId = existing != null ? existing.getCategoryId() : null;
        List<Category> choices = TransactionMapper.selectableCategoriesForForm(
                viewModel.getCategories().getValue(),
                "expense",
                existingCategoryId
        );
        if (choices.isEmpty()) {
            Snackbar.make(binding.getRoot(), "No active expense category available", Snackbar.LENGTH_SHORT).show();
            return;
        }

        DialogBudgetFormBinding dialogBinding = DialogBudgetFormBinding.inflate(getLayoutInflater());
        dialogBinding.inputBudgetMonth.setText(existing != null ? existing.getMonth() : viewModel.getCurrentMonth());

        List<String> labels = new ArrayList<>(choices.size());
        int selectedIndex = 0;
        for (int i = 0; i < choices.size(); i++) {
            Category c = choices.get(i);
            labels.add(c.isArchived() ? c.getName() + " (archived)" : c.getName());
            if (existingCategoryId != null && existingCategoryId.equals(c.getId())) {
                selectedIndex = i;
            }
        }
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                labels
        );
        dialogBinding.spinnerBudgetCategory.setAdapter(catAdapter);
        dialogBinding.spinnerBudgetCategory.setSelection(selectedIndex);

        if (existing != null) {
            dialogBinding.inputBudgetLimit.setText(formatPaiseForInput(existing.getLimitPaise()));
        }

        String title = existing == null ? "Add Budget" : "Edit Budget";
        String positiveLabel = existing == null ? "Add" : "Save";

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(dialogBinding.getRoot())
                .setNegativeButton("Cancel", null)
                .setPositiveButton(positiveLabel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialogBinding.layoutBudgetMonth.setError(null);
            dialogBinding.layoutBudgetLimit.setError(null);

            String month = dialogBinding.inputBudgetMonth.getText() != null
                    ? dialogBinding.inputBudgetMonth.getText().toString().trim()
                    : "";
            if (!BudgetsViewModel.isValidMonth(month)) {
                dialogBinding.layoutBudgetMonth.setError("Enter a valid YYYY-MM month");
                return;
            }

            String rawLimit = dialogBinding.inputBudgetLimit.getText() != null
                    ? dialogBinding.inputBudgetLimit.getText().toString().trim()
                    : "";
            long limitPaise;
            try {
                limitPaise = MoneyFormat.parseInrToPaise(rawLimit);
            } catch (IllegalArgumentException ex) {
                dialogBinding.layoutBudgetLimit.setError(ex.getMessage());
                return;
            }
            if (limitPaise <= 0L) {
                dialogBinding.layoutBudgetLimit.setError("Budget limit must be greater than zero");
                return;
            }

            int pos = dialogBinding.spinnerBudgetCategory.getSelectedItemPosition();
            if (pos < 0 || pos >= choices.size()) {
                return;
            }
            String categoryId = choices.get(pos).getId();

            if (existing == null) {
                viewModel.createBudget(month, categoryId, limitPaise);
            } else {
                viewModel.updateBudget(existing.getId(), month, categoryId, limitPaise);
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void confirmDelete(Budget budget) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete budget?")
                .setMessage("Delete the budget for " + budget.getMonth() + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> viewModel.deleteBudget(budget))
                .show();
    }

    private static String formatPaiseForInput(long paise) {
        if (paise % 100 == 0) {
            return String.valueOf(paise / 100);
        }
        return BigDecimal.valueOf(paise)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.UNNECESSARY)
                .toPlainString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
