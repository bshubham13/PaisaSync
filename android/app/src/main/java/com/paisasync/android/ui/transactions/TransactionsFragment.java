package com.paisasync.android.ui.transactions;

import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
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
import com.paisasync.android.data.remote.dto.TransactionRequestDto;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.TransactionRepository;
import com.paisasync.android.databinding.DialogTransactionFormBinding;
import com.paisasync.android.databinding.FragmentTransactionsBinding;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Transactions list, filter, pagination, and CRUD screen for all 4 classifications. */
public class TransactionsFragment extends Fragment {

    private static final String STATE_FILTER = "selected_tx_filter";
    private static final String STATE_SEARCH_QUERY = "selected_tx_search_query";
    private static final long SEARCH_DEBOUNCE_MS = 300L;
    private static final String[] CLASSIFICATIONS = {
            Transaction.EXPENSE,
            Transaction.INCOME,
            Transaction.TRANSFER,
            Transaction.LOAN_RECEIVED
    };
    private static final String[] CLASSIFICATION_LABELS = {
            "Expense",
            "Income",
            "Transfer",
            "Loan received"
    };

    private FragmentTransactionsBinding binding;
    private TransactionsViewModel viewModel;
    private TransactionsAdapter adapter;
    private long lastSeenRestoreGen = -1L;
    private boolean suppressingChipCallback = false;
    private boolean suppressingSearchCallback = false;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearchRunnable;
    private TextWatcher searchTextWatcher;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentTransactionsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        PaisaSyncApp app = (PaisaSyncApp) requireActivity().getApplication();
        TransactionRepository txRepo = app.getTransactionRepository();
        AccountRepository accRepo = app.getAccountRepository();
        CategoryRepository catRepo = app.getCategoryRepository();
        AnalyticsRepository analyticsRepo = app.getAnalyticsRepository();

        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new TransactionsViewModel(txRepo, accRepo, catRepo, analyticsRepo);
            }
        }).get(TransactionsViewModel.class);

        if (savedInstanceState != null && viewModel.getState().getValue() == null) {
            viewModel.restoreFiltersWithoutReload(
                    savedInstanceState.getString(STATE_FILTER, null),
                    savedInstanceState.getString(STATE_SEARCH_QUERY, null)
            );
        }

        adapter = new TransactionsAdapter(new TransactionsAdapter.TransactionActionListener() {
            @Override
            public void onEditTransaction(Transaction transaction) {
                showTransactionDialog(transaction);
            }

            @Override
            public void onDeleteTransaction(Transaction transaction) {
                confirmDelete(transaction);
            }
        });

        binding.transactionsRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.transactionsRecycler.setAdapter(adapter);

        syncChipWithFilter(viewModel.getCurrentFilter());
        setupSearchControls();
        binding.filterChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (suppressingChipCallback || checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipExpense) {
                viewModel.setClassificationFilter(Transaction.EXPENSE);
            } else if (id == R.id.chipIncome) {
                viewModel.setClassificationFilter(Transaction.INCOME);
            } else if (id == R.id.chipTransfer) {
                viewModel.setClassificationFilter(Transaction.TRANSFER);
            } else if (id == R.id.chipLoan) {
                viewModel.setClassificationFilter(Transaction.LOAN_RECEIVED);
            } else {
                viewModel.setClassificationFilter(null);
            }
        });

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.refreshAll());
        binding.retryButton.setOnClickListener(v -> viewModel.refreshAll());
        binding.loadMoreButton.setOnClickListener(v -> viewModel.loadNextPage());
        binding.addTransactionFab.setOnClickListener(v -> showTransactionDialog(null));

        viewModel.getSelectedFilter().observe(getViewLifecycleOwner(), this::syncChipWithFilter);
        viewModel.getSummaryMetrics().observe(getViewLifecycleOwner(), this::renderSummaryMetrics);
        viewModel.getAccounts().observe(getViewLifecycleOwner(), accs ->
                adapter.updateLookups(accs, viewModel.getCategories().getValue()));
        viewModel.getCategories().observe(getViewLifecycleOwner(), cats ->
                adapter.updateLookups(viewModel.getAccounts().getValue(), cats));
        viewModel.getHasNext().observe(getViewLifecycleOwner(), hasNext -> updateLoadMoreVisibility());
        viewModel.getLoadingMore().observe(getViewLifecycleOwner(), loadingMore -> updateLoadMoreVisibility());
        viewModel.getMutationInProgress().observe(getViewLifecycleOwner(), inFlight -> {
            if (binding != null) {
                binding.addTransactionFab.setEnabled(!Boolean.TRUE.equals(inFlight));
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
            outState.putString(STATE_FILTER, viewModel.getCurrentFilter());
            outState.putString(STATE_SEARCH_QUERY, viewModel.getCurrentSearchQuery());
        }
    }

    private void setupSearchControls() {
        binding.etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                cancelPendingSearch();
                String text = binding.etSearch.getText() != null
                        ? binding.etSearch.getText().toString()
                        : "";
                viewModel.setSearchQuery(text);
                return true;
            }
            return false;
        });

        binding.btnClearSearch.setOnClickListener(v -> {
            cancelPendingSearch();
            suppressingSearchCallback = true;
            binding.etSearch.setText("");
            suppressingSearchCallback = false;
            updateClearSearchVisibility(null);
            viewModel.setSearchQuery(null);
        });
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        if (binding == null) {
            return;
        }
        String existingQuery = viewModel.getCurrentSearchQuery();
        String desired = existingQuery != null ? existingQuery : "";
        String currentText = binding.etSearch.getText() != null
                ? binding.etSearch.getText().toString()
                : "";
        if (!desired.equals(currentText)) {
            suppressingSearchCallback = true;
            binding.etSearch.setText(desired);
            suppressingSearchCallback = false;
        }
        updateClearSearchVisibility(desired);

        if (searchTextWatcher != null) {
            binding.etSearch.removeTextChangedListener(searchTextWatcher);
        }
        searchTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressingSearchCallback) {
                    return;
                }
                String text = s != null ? s.toString() : "";
                updateClearSearchVisibility(text);
                cancelPendingSearch();
                pendingSearchRunnable = () -> viewModel.setSearchQuery(text);
                searchHandler.postDelayed(pendingSearchRunnable, SEARCH_DEBOUNCE_MS);
            }
        };
        binding.etSearch.addTextChangedListener(searchTextWatcher);
    }

    private void updateClearSearchVisibility(@Nullable String query) {
        if (binding == null) {
            return;
        }
        boolean hasText = query != null && !query.trim().isEmpty();
        binding.btnClearSearch.setVisibility(hasText ? View.VISIBLE : View.GONE);
    }

    private void cancelPendingSearch() {
        if (pendingSearchRunnable != null) {
            searchHandler.removeCallbacks(pendingSearchRunnable);
            pendingSearchRunnable = null;
        }
    }

    private void renderSummaryMetrics(@Nullable TransactionsViewModel.SummaryMetrics metrics) {
        if (binding == null) {
            return;
        }
        if (metrics == null) {
            binding.summaryMetricsRow.setVisibility(View.GONE);
            return;
        }
        binding.summaryMetricsRow.setVisibility(View.VISIBLE);
        NumberFormat intFmt = NumberFormat.getIntegerInstance(new Locale("en", "IN"));
        binding.tvSummaryCount.setText(intFmt.format(metrics.getTotalCount()));
        binding.tvSummaryIncome.setText(
                metrics.getIncomePaise() != null ? MoneyFormat.formatPaise(metrics.getIncomePaise()) : "—"
        );
        binding.tvSummaryExpenses.setText(
                metrics.getExpensesPaise() != null ? MoneyFormat.formatPaise(metrics.getExpensesPaise()) : "—"
        );
    }

    private void syncChipWithFilter(@Nullable String filter) {
        if (binding == null) {
            return;
        }
        int desiredId;
        if (Transaction.EXPENSE.equals(filter)) {
            desiredId = R.id.chipExpense;
        } else if (Transaction.INCOME.equals(filter)) {
            desiredId = R.id.chipIncome;
        } else if (Transaction.TRANSFER.equals(filter)) {
            desiredId = R.id.chipTransfer;
        } else if (Transaction.LOAN_RECEIVED.equals(filter)) {
            desiredId = R.id.chipLoan;
        } else {
            desiredId = R.id.chipAll;
        }
        if (binding.filterChipGroup.getCheckedChipId() != desiredId) {
            suppressingChipCallback = true;
            binding.filterChipGroup.check(desiredId);
            suppressingChipCallback = false;
        }
    }

    private void renderState(UiState<List<Transaction>> state) {
        binding.swipeRefresh.setRefreshing(false);
        binding.loadingBar.setVisibility(View.GONE);
        binding.emptyView.setVisibility(View.GONE);
        binding.errorView.setVisibility(View.GONE);

        if (state == null) {
            updateLoadMoreVisibility();
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.loadingBar.setVisibility(View.VISIBLE);
                binding.loadMoreButton.setVisibility(View.GONE);
                break;
            case SUCCESS:
                binding.transactionsRecycler.setVisibility(View.VISIBLE);
                adapter.submitList(state.getData());
                updateLoadMoreVisibility();
                break;
            case EMPTY:
                adapter.submitList(new ArrayList<>());
                binding.transactionsRecycler.setVisibility(View.GONE);
                binding.emptyView.setVisibility(View.VISIBLE);
                binding.loadMoreButton.setVisibility(View.GONE);
                break;
            case ERROR:
                adapter.submitList(new ArrayList<>());
                binding.transactionsRecycler.setVisibility(View.GONE);
                binding.errorView.setVisibility(View.VISIBLE);
                binding.errorText.setText(state.getErrorMessage() != null
                        ? state.getErrorMessage()
                        : "Could not load transactions");
                binding.loadMoreButton.setVisibility(View.GONE);
                break;
        }
    }

    private void updateLoadMoreVisibility() {
        if (binding == null) {
            return;
        }
        UiState<List<Transaction>> current = viewModel.getState().getValue();
        boolean isSuccess = current != null && current.getStatus() == UiState.Status.SUCCESS;
        boolean show = isSuccess && Boolean.TRUE.equals(viewModel.getHasNext().getValue());
        boolean loadingMore = Boolean.TRUE.equals(viewModel.getLoadingMore().getValue());
        binding.loadMoreButton.setVisibility(show ? View.VISIBLE : View.GONE);
        binding.loadMoreButton.setEnabled(!loadingMore);
        binding.loadMoreButton.setText(loadingMore ? "Loading…" : "Load more");
    }

    private void showTransactionDialog(@Nullable Transaction existing) {
        List<Account> availableAccounts = viewModel.getAccounts().getValue();
        if (availableAccounts == null || availableAccounts.isEmpty()) {
            Snackbar.make(binding.getRoot(), "Add an account first before recording transactions", Snackbar.LENGTH_SHORT).show();
            return;
        }
        List<Category> allCategories = viewModel.getCategories().getValue();

        DialogTransactionFormBinding dialogBinding = DialogTransactionFormBinding.inflate(getLayoutInflater());

        ArrayAdapter<String> classAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                CLASSIFICATION_LABELS
        );
        dialogBinding.spinnerClassification.setAdapter(classAdapter);

        List<String> accountNames = new ArrayList<>(availableAccounts.size());
        for (Account account : availableAccounts) {
            accountNames.add(account.getName());
        }
        ArrayAdapter<String> accountAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                accountNames
        );
        dialogBinding.spinnerAccount.setAdapter(accountAdapter);
        dialogBinding.spinnerFromAccount.setAdapter(accountAdapter);
        dialogBinding.spinnerToAccount.setAdapter(accountAdapter);

        final List<Category> activeCategoryChoices = new ArrayList<>();
        String existingCategoryId = existing != null ? existing.getCategoryId() : null;

        Runnable updateCategorySpinner = () -> {
            int pos = dialogBinding.spinnerClassification.getSelectedItemPosition();
            String cls = pos >= 0 && pos < CLASSIFICATIONS.length ? CLASSIFICATIONS[pos] : Transaction.EXPENSE;
            if (Transaction.TRANSFER.equals(cls)) {
                dialogBinding.groupSingleAccount.setVisibility(View.GONE);
                dialogBinding.groupTransferAccounts.setVisibility(View.VISIBLE);
                dialogBinding.groupCategory.setVisibility(View.GONE);
                dialogBinding.layoutTxMerchant.setHint("Transfer label (optional)");
                return;
            }
            dialogBinding.groupSingleAccount.setVisibility(View.VISIBLE);
            dialogBinding.groupTransferAccounts.setVisibility(View.GONE);
            dialogBinding.layoutTxMerchant.setHint("Merchant / title");

            if (Transaction.LOAN_RECEIVED.equals(cls)) {
                dialogBinding.groupCategory.setVisibility(View.GONE);
                activeCategoryChoices.clear();
                return;
            }

            dialogBinding.groupCategory.setVisibility(View.VISIBLE);
            String catType = Transaction.INCOME.equals(cls) ? "income" : "expense";
            activeCategoryChoices.clear();
            activeCategoryChoices.addAll(
                    TransactionMapper.selectableCategoriesForForm(allCategories, catType, existingCategoryId)
            );
            List<String> labels = new ArrayList<>(activeCategoryChoices.size());
            int selectedIndex = 0;
            for (int i = 0; i < activeCategoryChoices.size(); i++) {
                Category c = activeCategoryChoices.get(i);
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
            dialogBinding.spinnerCategory.setAdapter(catAdapter);
            if (!labels.isEmpty()) {
                dialogBinding.spinnerCategory.setSelection(selectedIndex);
            }
        };

        if (existing != null) {
            dialogBinding.spinnerClassification.setSelection(findClassificationIndex(existing.getClassification()));
            dialogBinding.inputTxAmount.setText(formatPaiseForInput(existing.getAmountPaise()));
            dialogBinding.inputTxMerchant.setText(existing.getMerchant());
            dialogBinding.inputTxDate.setText(existing.getTxDate());
            dialogBinding.inputTxDescription.setText(existing.getDescription() != null ? existing.getDescription() : "");
            if (existing.isTransfer()) {
                dialogBinding.spinnerFromAccount.setSelection(findAccountIndex(availableAccounts, existing.getFromAccountId()));
                dialogBinding.spinnerToAccount.setSelection(findAccountIndex(availableAccounts, existing.getToAccountId()));
            } else {
                dialogBinding.spinnerAccount.setSelection(findAccountIndex(availableAccounts, existing.getAccountId()));
            }
        } else {
            String today = formatToday();
            dialogBinding.inputTxDate.setText(today);
            if (availableAccounts.size() > 1) {
                dialogBinding.spinnerToAccount.setSelection(1);
            }
        }

        updateCategorySpinner.run();
        dialogBinding.spinnerClassification.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateCategorySpinner.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        dialogBinding.inputTxDate.setOnClickListener(v -> showDatePicker(dialogBinding));

        String title = existing == null ? "Add Transaction" : "Edit Transaction";
        String positiveLabel = existing == null ? "Add" : "Save";

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(dialogBinding.getRoot())
                .setNegativeButton("Cancel", null)
                .setPositiveButton(positiveLabel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialogBinding.layoutTxAmount.setError(null);
            dialogBinding.layoutTxMerchant.setError(null);
            dialogBinding.layoutTxDate.setError(null);
            dialogBinding.txFormInlineError.setVisibility(View.GONE);

            int clsPos = dialogBinding.spinnerClassification.getSelectedItemPosition();
            String cls = clsPos >= 0 && clsPos < CLASSIFICATIONS.length ? CLASSIFICATIONS[clsPos] : Transaction.EXPENSE;

            String rawAmount = dialogBinding.inputTxAmount.getText() != null
                    ? dialogBinding.inputTxAmount.getText().toString().trim()
                    : "";
            long amountPaise;
            try {
                amountPaise = MoneyFormat.parseInrToPaise(rawAmount);
            } catch (IllegalArgumentException ex) {
                dialogBinding.layoutTxAmount.setError(ex.getMessage());
                return;
            }
            if (amountPaise <= 0L) {
                dialogBinding.layoutTxAmount.setError("Amount must be greater than zero");
                return;
            }

            String merchant = dialogBinding.inputTxMerchant.getText() != null
                    ? dialogBinding.inputTxMerchant.getText().toString().trim()
                    : "";
            if (!Transaction.TRANSFER.equals(cls) && merchant.isEmpty()) {
                dialogBinding.layoutTxMerchant.setError("Merchant or title is required");
                return;
            }

            String txDate = dialogBinding.inputTxDate.getText() != null
                    ? dialogBinding.inputTxDate.getText().toString().trim()
                    : "";
            if (!txDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
                dialogBinding.layoutTxDate.setError("Choose a valid YYYY-MM-DD date");
                return;
            }

            String description = dialogBinding.inputTxDescription.getText() != null
                    ? dialogBinding.inputTxDescription.getText().toString().trim()
                    : "";

            String accountId = null;
            String fromAccountId = null;
            String toAccountId = null;
            String categoryId = null;

            if (Transaction.TRANSFER.equals(cls)) {
                if (availableAccounts.size() < 2) {
                    showInlineError(dialogBinding, "Add at least two accounts to record a transfer");
                    return;
                }
                int fromPos = dialogBinding.spinnerFromAccount.getSelectedItemPosition();
                int toPos = dialogBinding.spinnerToAccount.getSelectedItemPosition();
                fromAccountId = availableAccounts.get(fromPos).getId();
                toAccountId = availableAccounts.get(toPos).getId();
                if (fromAccountId.equals(toAccountId)) {
                    showInlineError(dialogBinding, "Source and destination accounts must be different");
                    return;
                }
            } else {
                int accPos = dialogBinding.spinnerAccount.getSelectedItemPosition();
                accountId = availableAccounts.get(accPos).getId();
                if (!Transaction.LOAN_RECEIVED.equals(cls)) {
                    if (activeCategoryChoices.isEmpty()) {
                        showInlineError(dialogBinding, "No active category available for this type");
                        return;
                    }
                    int catPos = dialogBinding.spinnerCategory.getSelectedItemPosition();
                    categoryId = activeCategoryChoices.get(catPos).getId();
                }
            }

            TransactionRequestDto request = TransactionMapper.toRequestDto(
                    cls,
                    amountPaise,
                    merchant,
                    txDate,
                    categoryId,
                    accountId,
                    fromAccountId,
                    toAccountId,
                    description
            );

            if (existing == null) {
                viewModel.createTransaction(request);
            } else {
                viewModel.updateTransaction(existing.getId(), request);
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showDatePicker(DialogTransactionFormBinding dialogBinding) {
        Calendar cal = Calendar.getInstance();
        String current = dialogBinding.inputTxDate.getText() != null
                ? dialogBinding.inputTxDate.getText().toString().trim()
                : "";
        if (current.matches("\\d{4}-\\d{2}-\\d{2}")) {
            String[] parts = current.split("-");
            cal.set(
                    Integer.parseInt(parts[0]),
                    Integer.parseInt(parts[1]) - 1,
                    Integer.parseInt(parts[2])
            );
        }
        new DatePickerDialog(
                requireContext(),
                (picker, year, month, dayOfMonth) -> dialogBinding.inputTxDate.setText(
                        String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                ),
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void confirmDelete(Transaction tx) {
        String label = tx.getMerchant() != null && !tx.getMerchant().isEmpty() ? tx.getMerchant() : "this transaction";
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete transaction?")
                .setMessage("Delete \"" + label + "\"? Account balances will refresh from the server.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> viewModel.deleteTransaction(tx))
                .show();
    }

    private static void showInlineError(DialogTransactionFormBinding dialogBinding, String message) {
        dialogBinding.txFormInlineError.setText(message);
        dialogBinding.txFormInlineError.setVisibility(View.VISIBLE);
    }

    private static int findClassificationIndex(String classification) {
        for (int i = 0; i < CLASSIFICATIONS.length; i++) {
            if (CLASSIFICATIONS[i].equals(classification)) {
                return i;
            }
        }
        return 0;
    }

    private static int findAccountIndex(List<Account> accounts, @Nullable String accountId) {
        if (accountId != null) {
            for (int i = 0; i < accounts.size(); i++) {
                if (accountId.equals(accounts.get(i).getId())) {
                    return i;
                }
            }
        }
        return 0;
    }

    private static String formatToday() {
        Calendar cal = Calendar.getInstance();
        return String.format(
                Locale.ROOT,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
        );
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
        cancelPendingSearch();
        if (binding != null && searchTextWatcher != null) {
            binding.etSearch.removeTextChangedListener(searchTextWatcher);
            searchTextWatcher = null;
        }
        super.onDestroyView();
        binding = null;
    }
}
