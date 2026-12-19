package com.paisasync.android.ui.transactions;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.remote.dto.TransactionRequestDto;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.data.repository.TransactionRepository;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TransactionsViewModel extends ViewModel {

    public static final class SummaryMetrics {
        private final long totalCount;
        private final Long incomePaise;
        private final Long expensesPaise;

        public SummaryMetrics(long totalCount, Long incomePaise, Long expensesPaise) {
            this.totalCount = totalCount;
            this.incomePaise = incomePaise;
            this.expensesPaise = expensesPaise;
        }

        public long getTotalCount() {
            return totalCount;
        }

        public Long getIncomePaise() {
            return incomePaise;
        }

        public Long getExpensesPaise() {
            return expensesPaise;
        }
    }

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final AnalyticsRepository analyticsRepository;

    private final MutableLiveData<UiState<List<Transaction>>> state = new MutableLiveData<>();
    private final MutableLiveData<List<Account>> accounts = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<List<Category>> categories = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<String> selectedFilter = new MutableLiveData<>(null);
    private final MutableLiveData<String> searchQuery = new MutableLiveData<>(null);
    private final MutableLiveData<SummaryMetrics> summaryMetrics = new MutableLiveData<>();
    private final MutableLiveData<Boolean> hasNext = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> loadingMore = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> mutationInProgress = new MutableLiveData<>(false);
    private final MutableLiveData<String> message = new MutableLiveData<>();

    private final List<Transaction> loadedItems = new ArrayList<>();
    private int currentPage = 0;
    private long latestTotalElements = 0L;
    private boolean latestHasNext = false;
    private FinancialOverview allTimeOverview;

    private long txLoadGeneration = 0L;
    private long accountsLoadGeneration = 0L;
    private long categoriesLoadGeneration = 0L;
    private long overviewLoadGeneration = 0L;

    private RequestHandle activeTxHandle;
    private RequestHandle activeAccountsHandle;
    private RequestHandle activeCategoriesHandle;
    private RequestHandle activeOverviewHandle;

    public TransactionsViewModel(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository
    ) {
        this(transactionRepository, accountRepository, categoryRepository, null);
    }

    public TransactionsViewModel(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            AnalyticsRepository analyticsRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.analyticsRepository = analyticsRepository;
    }

    public LiveData<UiState<List<Transaction>>> getState() {
        return state;
    }

    public LiveData<List<Account>> getAccounts() {
        return accounts;
    }

    public LiveData<List<Category>> getCategories() {
        return categories;
    }

    public LiveData<String> getSelectedFilter() {
        return selectedFilter;
    }

    public LiveData<String> getSearchQuery() {
        return searchQuery;
    }

    public String getCurrentSearchQuery() {
        return searchQuery.getValue();
    }

    public LiveData<SummaryMetrics> getSummaryMetrics() {
        return summaryMetrics;
    }

    public String getCurrentFilter() {
        return selectedFilter.getValue();
    }

    public LiveData<Boolean> getHasNext() {
        return hasNext;
    }

    public LiveData<Boolean> getLoadingMore() {
        return loadingMore;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<Boolean> getMutationInProgress() {
        return mutationInProgress;
    }

    public boolean isMutationInProgress() {
        return Boolean.TRUE.equals(mutationInProgress.getValue());
    }

    public void clearMessage() {
        message.setValue(null);
    }

    public void setClassificationFilter(String classification) {
        String normalized = normalizeFilter(classification);
        String current = selectedFilter.getValue();
        if ((normalized == null && current == null) || (normalized != null && normalized.equals(current))) {
            return;
        }
        selectedFilter.setValue(normalized);
        loadFirstPage();
    }

    public void setSearchQuery(String query) {
        String normalized = normalizeQuery(query);
        String current = searchQuery.getValue();
        if ((normalized == null && current == null) || (normalized != null && normalized.equals(current))) {
            return;
        }
        searchQuery.setValue(normalized);
        loadFirstPage();
    }

    public void restoreFilterWithoutReload(String classification) {
        selectedFilter.setValue(normalizeFilter(classification));
    }

    public void restoreFiltersWithoutReload(String classification, String query) {
        selectedFilter.setValue(normalizeFilter(classification));
        searchQuery.setValue(normalizeQuery(query));
    }

    /** Initial load or full refresh: reloads transactions (page 0), accounts, categories, and overview. */
    public void refreshAll() {
        loadFirstPage();
        refreshAccounts();
        refreshCategories();
        refreshOverviewTotals();
    }

    public void loadFirstPage() {
        cancelHandle(activeTxHandle);
        activeTxHandle = null;
        final long requestId = ++txLoadGeneration;
        currentPage = 0;
        latestTotalElements = 0L;
        latestHasNext = false;
        summaryMetrics.setValue(null);
        loadingMore.setValue(false);
        hasNext.setValue(false);
        state.setValue(UiState.loading());

        activeTxHandle = transactionRepository.listTransactions(
                selectedFilter.getValue(),
                null,
                null,
                null,
                null,
                searchQuery.getValue(),
                0,
                TransactionRepository.DEFAULT_PAGE_SIZE,
                TransactionRepository.DEFAULT_SORT,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
                        if (requestId != txLoadGeneration) {
                            return;
                        }
                        activeTxHandle = null;
                        loadedItems.clear();
                        if (data != null && data.getItems() != null) {
                            loadedItems.addAll(data.getItems());
                            currentPage = data.getPage();
                            latestTotalElements = data.getTotalElements();
                            latestHasNext = data.isHasNext();
                            hasNext.setValue(latestHasNext);
                        } else {
                            currentPage = 0;
                            latestTotalElements = 0L;
                            latestHasNext = false;
                            hasNext.setValue(false);
                        }
                        if (loadedItems.isEmpty()) {
                            state.setValue(UiState.empty());
                        } else {
                            state.setValue(UiState.success(new ArrayList<>(loadedItems)));
                        }
                        recomputeSummaryMetrics();
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (requestId != txLoadGeneration) {
                            return;
                        }
                        activeTxHandle = null;
                        latestTotalElements = 0L;
                        latestHasNext = false;
                        hasNext.setValue(false);
                        summaryMetrics.setValue(null);
                        state.setValue(UiState.error(error.getMessage()));
                    }
                }
        );
    }

    public void loadNextPage() {
        if (!Boolean.TRUE.equals(hasNext.getValue()) || Boolean.TRUE.equals(loadingMore.getValue())) {
            return;
        }
        final int nextPage = currentPage + 1;
        final long requestId = txLoadGeneration;
        loadingMore.setValue(true);

        activeTxHandle = transactionRepository.listTransactions(
                selectedFilter.getValue(),
                null,
                null,
                null,
                null,
                searchQuery.getValue(),
                nextPage,
                TransactionRepository.DEFAULT_PAGE_SIZE,
                TransactionRepository.DEFAULT_SORT,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
                        if (requestId != txLoadGeneration) {
                            return;
                        }
                        activeTxHandle = null;
                        loadingMore.setValue(false);
                        if (data != null) {
                            appendUnique(data.getItems());
                            currentPage = data.getPage();
                            latestTotalElements = data.getTotalElements();
                            latestHasNext = data.isHasNext();
                            hasNext.setValue(latestHasNext);
                        } else {
                            latestHasNext = false;
                            hasNext.setValue(false);
                        }
                        if (loadedItems.isEmpty()) {
                            state.setValue(UiState.empty());
                        } else {
                            state.setValue(UiState.success(new ArrayList<>(loadedItems)));
                        }
                        recomputeSummaryMetrics();
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (requestId != txLoadGeneration) {
                            return;
                        }
                        activeTxHandle = null;
                        loadingMore.setValue(false);
                        message.setValue(error.getMessage());
                    }
                }
        );
    }

    public void refreshAccounts() {
        cancelHandle(activeAccountsHandle);
        activeAccountsHandle = null;
        final long requestId = ++accountsLoadGeneration;
        activeAccountsHandle = accountRepository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
                if (requestId != accountsLoadGeneration) {
                    return;
                }
                activeAccountsHandle = null;
                accounts.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != accountsLoadGeneration) {
                    return;
                }
                activeAccountsHandle = null;
            }
        });
    }

    /** Always loads archived categories so historical transactions resolve cleanly. */
    public void refreshCategories() {
        cancelHandle(activeCategoriesHandle);
        activeCategoriesHandle = null;
        final long requestId = ++categoriesLoadGeneration;
        activeCategoriesHandle = categoryRepository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                if (requestId != categoriesLoadGeneration) {
                    return;
                }
                activeCategoriesHandle = null;
                categories.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != categoriesLoadGeneration) {
                    return;
                }
                activeCategoriesHandle = null;
            }
        });
    }

    public void createTransaction(TransactionRequestDto request) {
        if (!beginMutation()) {
            return;
        }
        transactionRepository.createTransaction(request, new ResultCallback<Transaction>() {
            @Override
            public void onSuccess(Transaction data) {
                endMutation();
                message.setValue("Transaction added");
                refreshAll();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void updateTransaction(String id, TransactionRequestDto request) {
        if (!beginMutation()) {
            return;
        }
        transactionRepository.updateTransaction(id, request, new ResultCallback<Transaction>() {
            @Override
            public void onSuccess(Transaction data) {
                endMutation();
                message.setValue("Transaction updated");
                refreshAll();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void deleteTransaction(Transaction transaction) {
        if (!beginMutation()) {
            return;
        }
        transactionRepository.deleteTransaction(transaction.getId(), new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                endMutation();
                message.setValue("Transaction deleted");
                refreshAll();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    private boolean beginMutation() {
        if (Boolean.TRUE.equals(mutationInProgress.getValue())) {
            return false;
        }
        mutationInProgress.setValue(true);
        return true;
    }

    private void endMutation() {
        mutationInProgress.setValue(false);
    }

    private void appendUnique(List<Transaction> newItems) {
        if (newItems == null || newItems.isEmpty()) {
            return;
        }
        Map<String, Transaction> byId = new LinkedHashMap<>();
        for (Transaction existing : loadedItems) {
            byId.put(existing.getId(), existing);
        }
        for (Transaction incoming : newItems) {
            byId.put(incoming.getId(), incoming);
        }
        loadedItems.clear();
        loadedItems.addAll(byId.values());
    }

    private void refreshOverviewTotals() {
        if (analyticsRepository == null) {
            return;
        }
        cancelHandle(activeOverviewHandle);
        activeOverviewHandle = null;
        final long requestId = ++overviewLoadGeneration;
        activeOverviewHandle = analyticsRepository.getOverview(
                AnalyticsRepository.TIMEFRAME_ALL,
                new ResultCallback<FinancialOverview>() {
                    @Override
                    public void onSuccess(FinancialOverview data) {
                        if (requestId != overviewLoadGeneration) {
                            return;
                        }
                        activeOverviewHandle = null;
                        allTimeOverview = data;
                        recomputeSummaryMetrics();
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (requestId != overviewLoadGeneration) {
                            return;
                        }
                        activeOverviewHandle = null;
                        allTimeOverview = null;
                        recomputeSummaryMetrics();
                    }
                }
        );
    }

    private void recomputeSummaryMetrics() {
        UiState<List<Transaction>> currentState = state.getValue();
        if (currentState == null
                || currentState.getStatus() == UiState.Status.LOADING
                || currentState.getStatus() == UiState.Status.ERROR) {
            summaryMetrics.setValue(null);
            return;
        }
        String filter = selectedFilter.getValue();
        String query = searchQuery.getValue();
        if (Transaction.TRANSFER.equals(filter) || Transaction.LOAN_RECEIVED.equals(filter)) {
            summaryMetrics.setValue(new SummaryMetrics(latestTotalElements, 0L, 0L));
            return;
        }
        if (query == null) {
            if (allTimeOverview == null) {
                summaryMetrics.setValue(new SummaryMetrics(latestTotalElements, null, null));
                return;
            }
            Long income = Transaction.EXPENSE.equals(filter) ? 0L : allTimeOverview.getIncomePaise();
            Long expenses = Transaction.INCOME.equals(filter) ? 0L : allTimeOverview.getExpensesPaise();
            summaryMetrics.setValue(new SummaryMetrics(latestTotalElements, income, expenses));
            return;
        }
        if (latestHasNext) {
            summaryMetrics.setValue(new SummaryMetrics(latestTotalElements, null, null));
            return;
        }
        Long incomeSum = sumLoadedByClassification(Transaction.INCOME);
        Long expenseSum = sumLoadedByClassification(Transaction.EXPENSE);
        summaryMetrics.setValue(new SummaryMetrics(latestTotalElements, incomeSum, expenseSum));
    }

    private Long sumLoadedByClassification(String classification) {
        long total = 0L;
        for (Transaction tx : loadedItems) {
            if (classification.equals(tx.getClassification())) {
                try {
                    total = Math.addExact(total, tx.getAmountPaise());
                } catch (ArithmeticException ex) {
                    return null;
                }
            }
        }
        return total;
    }

    private static String normalizeQuery(String query) {
        if (query == null) {
            return null;
        }
        String trimmed = query.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeFilter(String classification) {
        if (Transaction.EXPENSE.equals(classification)
                || Transaction.INCOME.equals(classification)
                || Transaction.TRANSFER.equals(classification)
                || Transaction.LOAN_RECEIVED.equals(classification)) {
            return classification;
        }
        return null;
    }

    private static void cancelHandle(RequestHandle handle) {
        if (handle != null) {
            handle.cancel();
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        txLoadGeneration++;
        accountsLoadGeneration++;
        categoriesLoadGeneration++;
        overviewLoadGeneration++;
        cancelHandle(activeTxHandle);
        cancelHandle(activeAccountsHandle);
        cancelHandle(activeCategoriesHandle);
        cancelHandle(activeOverviewHandle);
        activeTxHandle = null;
        activeAccountsHandle = null;
        activeCategoriesHandle = null;
        activeOverviewHandle = null;
        endMutation();
    }
}
