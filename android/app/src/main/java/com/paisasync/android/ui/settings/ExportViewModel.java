package com.paisasync.android.ui.settings;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.export.DataExportFormatter;
import com.paisasync.android.core.export.DataExportFormatter.ExportFormat;
import com.paisasync.android.core.export.DataExportFormatter.ExportScope;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.data.repository.TransactionRepository;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ViewModel orchestrating multi-endpoint data fetching, pagination validation,
 * and background CSV/JSON/ZIP formatting for PaisaSync Data Export.
 */
public class ExportViewModel extends ViewModel {

    public enum Status {
        IDLE,
        LOADING,
        SUCCESS,
        ERROR
    }

    public enum ExportAction {
        SAVE,
        SHARE
    }

    public static final class ExportPayload {
        private final byte[] bytes;
        private final String fileName;
        private final String mimeType;
        private final ExportAction action;
        private final String summary;

        public ExportPayload(
                byte[] bytes,
                String fileName,
                String mimeType,
                ExportAction action,
                String summary
        ) {
            this.bytes = bytes;
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.action = action;
            this.summary = summary;
        }

        public byte[] getBytes() {
            return bytes;
        }

        public String getFileName() {
            return fileName;
        }

        public String getMimeType() {
            return mimeType;
        }

        public ExportAction getAction() {
            return action;
        }

        public String getSummary() {
            return summary;
        }
    }

    public static final class UiState {
        private final Status status;
        private final ExportPayload payload;
        private final String message;

        private UiState(Status status, ExportPayload payload, String message) {
            this.status = status;
            this.payload = payload;
            this.message = message;
        }

        public static UiState idle() {
            return new UiState(Status.IDLE, null, null);
        }

        public static UiState loading(String message) {
            return new UiState(Status.LOADING, null, message);
        }

        public static UiState success(ExportPayload payload, String message) {
            return new UiState(Status.SUCCESS, payload, message);
        }

        public static UiState error(String message) {
            return new UiState(Status.ERROR, null, message);
        }

        public Status getStatus() {
            return status;
        }

        @Nullable
        public ExportPayload getPayload() {
            return payload;
        }

        @Nullable
        public String getMessage() {
            return message;
        }
    }

    private static final int EXPORT_PAGE_SIZE = 100;
    private static final DateTimeFormatter FILE_TS_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US).withZone(ZoneId.systemDefault());

    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final BudgetRepository budgetRepository;
    private final TransactionRepository transactionRepository;
    private final Executor backgroundExecutor;
    @Nullable
    private final ExecutorService ownedExecutor;

    private final MutableLiveData<UiState> state = new MutableLiveData<>(UiState.idle());

    private long generation = 0L;
    private RequestHandle activeHandle;

    public ExportViewModel(
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            BudgetRepository budgetRepository,
            TransactionRepository transactionRepository
    ) {
        this(
                accountRepository,
                categoryRepository,
                budgetRepository,
                transactionRepository,
                Executors.newSingleThreadExecutor(),
                true
        );
    }

    ExportViewModel(
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            BudgetRepository budgetRepository,
            TransactionRepository transactionRepository,
            Executor executor
    ) {
        this(accountRepository, categoryRepository, budgetRepository, transactionRepository, executor, false);
    }

    private ExportViewModel(
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            BudgetRepository budgetRepository,
            TransactionRepository transactionRepository,
            Executor executor,
            boolean ownsExecutor
    ) {
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.budgetRepository = budgetRepository;
        this.transactionRepository = transactionRepository;
        this.backgroundExecutor = executor;
        this.ownedExecutor = ownsExecutor ? (ExecutorService) executor : null;
    }

    public LiveData<UiState> getState() {
        return state;
    }

    public boolean isExporting() {
        UiState current = state.getValue();
        return current != null && current.getStatus() == Status.LOADING;
    }

    public void consumePayload(String completionMessage) {
        UiState current = state.getValue();
        if (current != null && current.getStatus() == Status.SUCCESS) {
            state.setValue(UiState.success(null, completionMessage));
        }
    }

    public void reportDeliveryError(String errorMessage) {
        state.setValue(UiState.error(errorMessage));
    }

    public void startExport(
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action
    ) {
        if (isExporting()) {
            return;
        }
        String normalizedFrom = normalizeDate(fromDate);
        String normalizedTo = normalizeDate(toDate);
        if (scope != ExportScope.TRANSACTIONS && scope != ExportScope.COMPLETE) {
            normalizedFrom = null;
            normalizedTo = null;
        }
        if (normalizedFrom != null && normalizedTo != null) {
            try {
                if (LocalDate.parse(normalizedFrom).isAfter(LocalDate.parse(normalizedTo))) {
                    state.setValue(UiState.error("From date must not be after To date."));
                    return;
                }
            } catch (Exception ex) {
                state.setValue(UiState.error("Invalid date range."));
                return;
            }
        }

        cancelActiveHandle();
        final long gen = ++generation;
        state.setValue(UiState.loading("Preparing export…"));

        final String effectiveFrom = normalizedFrom;
        final String effectiveTo = normalizedTo;

        if (scope == ExportScope.ACCOUNTS) {
            fetchAccountsOnly(gen, scope, format, effectiveFrom, effectiveTo, action);
            return;
        }
        fetchCategoriesThenContinue(gen, scope, format, effectiveFrom, effectiveTo, action);
    }

    private void fetchAccountsOnly(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action
    ) {
        activeHandle = accountRepository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> accounts) {
                if (gen != generation) {
                    return;
                }
                activeHandle = null;
                List<Account> safeAccounts = accounts != null ? accounts : Collections.emptyList();
                formatInBackground(
                        gen, scope, format, fromDate, toDate, action,
                        safeAccounts, Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
                );
            }

            @Override
            public void onError(ApiError error) {
                handleFailure(gen, error);
            }
        });
    }

    private void fetchCategoriesThenContinue(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action
    ) {
        activeHandle = categoryRepository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> categories) {
                if (gen != generation) {
                    return;
                }
                activeHandle = null;
                List<Category> safeCategories = categories != null ? categories : Collections.emptyList();
                if (scope == ExportScope.CATEGORIES) {
                    formatInBackground(
                            gen, scope, format, fromDate, toDate, action,
                            Collections.emptyList(), safeCategories, Collections.emptyList(), Collections.emptyList()
                    );
                    return;
                }
                if (scope == ExportScope.BUDGETS) {
                    fetchBudgetsThenContinue(
                            gen, scope, format, fromDate, toDate, action,
                            Collections.emptyList(), safeCategories
                    );
                    return;
                }
                fetchAccountsThenContinue(gen, scope, format, fromDate, toDate, action, safeCategories);
            }

            @Override
            public void onError(ApiError error) {
                handleFailure(gen, error);
            }
        });
    }

    private void fetchAccountsThenContinue(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action,
            List<Category> categories
    ) {
        activeHandle = accountRepository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> accounts) {
                if (gen != generation) {
                    return;
                }
                activeHandle = null;
                List<Account> safeAccounts = accounts != null ? accounts : Collections.emptyList();
                if (scope == ExportScope.COMPLETE) {
                    fetchBudgetsThenContinue(gen, scope, format, fromDate, toDate, action, safeAccounts, categories);
                } else {
                    fetchTransactionsAllPages(
                            gen, scope, format, fromDate, toDate, action,
                            safeAccounts, categories, Collections.emptyList()
                    );
                }
            }

            @Override
            public void onError(ApiError error) {
                handleFailure(gen, error);
            }
        });
    }

    private void fetchBudgetsThenContinue(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action,
            List<Account> accounts,
            List<Category> categories
    ) {
        activeHandle = budgetRepository.listBudgets(null, new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList budgetList) {
                if (gen != generation) {
                    return;
                }
                activeHandle = null;
                List<Budget> safeBudgets = budgetList != null ? budgetList.getItems() : Collections.emptyList();
                if (scope == ExportScope.BUDGETS) {
                    formatInBackground(
                            gen, scope, format, fromDate, toDate, action,
                            accounts, categories, safeBudgets, Collections.emptyList()
                    );
                } else {
                    fetchTransactionsAllPages(
                            gen, scope, format, fromDate, toDate, action,
                            accounts, categories, safeBudgets
                    );
                }
            }

            @Override
            public void onError(ApiError error) {
                handleFailure(gen, error);
            }
        });
    }

    private void fetchTransactionsAllPages(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action,
            List<Account> accounts,
            List<Category> categories,
            List<Budget> budgets
    ) {
        Map<String, Transaction> collected = new LinkedHashMap<>();
        fetchTransactionPage(
                gen, scope, format, fromDate, toDate, action,
                accounts, categories, budgets,
                0, -1L, collected
        );
    }

    private void fetchTransactionPage(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action,
            List<Account> accounts,
            List<Category> categories,
            List<Budget> budgets,
            int page,
            long expectedTotal,
            Map<String, Transaction> collected
    ) {
        activeHandle = transactionRepository.listTransactions(
                null,
                null,
                null,
                fromDate,
                toDate,
                null,
                page,
                EXPORT_PAGE_SIZE,
                TransactionRepository.DEFAULT_SORT,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
                        if (gen != generation) {
                            return;
                        }
                        activeHandle = null;
                        if (data == null) {
                            state.setValue(UiState.error("Incomplete transaction response. Please retry."));
                            return;
                        }
                        long totalElements = page == 0 ? data.getTotalElements() : expectedTotal;
                        if (data.getItems() != null) {
                            for (Transaction tx : data.getItems()) {
                                collected.put(tx.getId(), tx);
                            }
                        }
                        if (data.isHasNext()) {
                            fetchTransactionPage(
                                    gen, scope, format, fromDate, toDate, action,
                                    accounts, categories, budgets,
                                    page + 1, totalElements, collected
                            );
                            return;
                        }
                        if (collected.size() != totalElements) {
                            state.setValue(UiState.error("Data changed during export. Please retry."));
                            return;
                        }
                        formatInBackground(
                                gen, scope, format, fromDate, toDate, action,
                                accounts, categories, budgets, new ArrayList<>(collected.values())
                        );
                    }

                    @Override
                    public void onError(ApiError error) {
                        handleFailure(gen, error);
                    }
                }
        );
    }

    private void formatInBackground(
            long gen,
            ExportScope scope,
            ExportFormat format,
            @Nullable String fromDate,
            @Nullable String toDate,
            ExportAction action,
            List<Account> accounts,
            List<Category> categories,
            List<Budget> budgets,
            List<Transaction> transactions
    ) {
        backgroundExecutor.execute(() -> {
            if (gen != generation) {
                return;
            }
            try {
                Instant now = Instant.now();
                String timestamp = FILE_TS_FORMAT.format(now);
                String ext;
                String mimeType;
                byte[] bytes;

                if (format == ExportFormat.JSON) {
                    ext = "json";
                    mimeType = "application/json";
                    bytes = DataExportFormatter.toJsonBytes(
                            scope, now.toString(), fromDate, toDate,
                            accounts, categories, budgets, transactions
                    );
                } else if (scope == ExportScope.COMPLETE) {
                    ext = "zip";
                    mimeType = "application/zip";
                    bytes = DataExportFormatter.completeZipBytes(transactions, accounts, categories, budgets);
                } else {
                    ext = "csv";
                    mimeType = "text/csv";
                    String csv;
                    switch (scope) {
                        case ACCOUNTS:
                            csv = DataExportFormatter.accountsCsv(accounts);
                            break;
                        case CATEGORIES:
                            csv = DataExportFormatter.categoriesCsv(categories);
                            break;
                        case BUDGETS:
                            csv = DataExportFormatter.budgetsCsv(budgets, categories);
                            break;
                        case TRANSACTIONS:
                        default:
                            csv = DataExportFormatter.transactionsCsv(transactions, accounts, categories);
                            break;
                    }
                    bytes = DataExportFormatter.toUtf8BomBytes(csv);
                }

                if (gen != generation) {
                    return;
                }
                String fileName = "paisasync-" + scope.getKey() + "-" + timestamp + "." + ext;
                String summary = buildSummary(scope, accounts, categories, budgets, transactions);
                ExportPayload payload = new ExportPayload(bytes, fileName, mimeType, action, summary);
                state.postValue(UiState.success(payload, summary));
            } catch (IOException ex) {
                if (gen == generation) {
                    state.postValue(UiState.error("Failed to build export file."));
                }
            }
        });
    }

    private static String buildSummary(
            ExportScope scope,
            List<Account> accounts,
            List<Category> categories,
            List<Budget> budgets,
            List<Transaction> transactions
    ) {
        switch (scope) {
            case ACCOUNTS:
                return accounts.size() + (accounts.size() == 1 ? " account" : " accounts") + " exported";
            case CATEGORIES:
                return categories.size() + (categories.size() == 1 ? " category" : " categories") + " exported";
            case BUDGETS:
                return budgets.size() + (budgets.size() == 1 ? " budget" : " budgets") + " exported";
            case TRANSACTIONS:
                return transactions.size() + (transactions.size() == 1 ? " transaction" : " transactions") + " exported";
            case COMPLETE:
            default:
                return String.format(
                        Locale.US,
                        "%d tx · %d accounts · %d categories · %d budgets",
                        transactions.size(),
                        accounts.size(),
                        categories.size(),
                        budgets.size()
                );
        }
    }

    private void handleFailure(long gen, ApiError error) {
        if (gen != generation) {
            return;
        }
        activeHandle = null;
        String msg = error != null && error.getMessage() != null
                ? error.getMessage()
                : "Export failed. Please retry.";
        state.setValue(UiState.error(msg));
    }

    @Nullable
    private static String normalizeDate(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void cancelActiveHandle() {
        if (activeHandle != null) {
            activeHandle.cancel();
            activeHandle = null;
        }
    }

    @Override
    protected void onCleared() {
        generation++;
        cancelActiveHandle();
        if (ownedExecutor != null) {
            ownedExecutor.shutdownNow();
        }
        super.onCleared();
    }
}
