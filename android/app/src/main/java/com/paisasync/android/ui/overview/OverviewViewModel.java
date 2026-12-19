package com.paisasync.android.ui.overview;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.data.repository.TransactionRepository;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * ViewModel backing the Overview dashboard with independent per-section states,
 * period selection, balance privacy toggle, and server-derived aggregates.
 */
public class OverviewViewModel extends ViewModel {

    public static final class AccountsData {
        private final List<Account> accounts;
        private final Long totalBalancePaise;
        private final boolean totalBalanceOverflow;

        public AccountsData(List<Account> accounts, Long totalBalancePaise, boolean totalBalanceOverflow) {
            this.accounts = accounts != null ? Collections.unmodifiableList(accounts) : Collections.emptyList();
            this.totalBalancePaise = totalBalancePaise;
            this.totalBalanceOverflow = totalBalanceOverflow;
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
    }

    private final AccountRepository accountRepository;
    private final AnalyticsRepository analyticsRepository;
    private final TransactionRepository transactionRepository;
    private final BudgetRepository budgetRepository;
    private final CategoryRepository categoryRepository;
    private final String currentMonth;

    private final MutableLiveData<String> selectedPeriod = new MutableLiveData<>();
    private final MutableLiveData<List<String>> availableMonths = new MutableLiveData<>();
    private final MutableLiveData<Boolean> balanceHidden = new MutableLiveData<>(Boolean.FALSE);

    private final MutableLiveData<UiState<AccountsData>> accountsState = new MutableLiveData<>();
    private final MutableLiveData<UiState<FinancialOverview>> overviewState = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<MonthlyComparison>>> cashFlowState = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<CategoryExpense>>> categoriesState = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<Transaction>>> recentTxState = new MutableLiveData<>();
    private final MutableLiveData<UiState<BudgetList>> budgetsState = new MutableLiveData<>();
    private final MutableLiveData<List<Category>> categoriesCatalog = new MutableLiveData<>(Collections.emptyList());

    private long globalGeneration = 0L;
    private long periodGeneration = 0L;

    private RequestHandle monthsHandle;
    private RequestHandle accountsHandle;
    private RequestHandle overviewHandle;
    private RequestHandle cashFlowHandle;
    private RequestHandle categoriesHandle;
    private RequestHandle recentTxHandle;
    private RequestHandle budgetsHandle;
    private RequestHandle catalogHandle;

    public OverviewViewModel(
            AccountRepository accountRepository,
            AnalyticsRepository analyticsRepository,
            TransactionRepository transactionRepository,
            BudgetRepository budgetRepository,
            CategoryRepository categoryRepository
    ) {
        this(
                accountRepository,
                analyticsRepository,
                transactionRepository,
                budgetRepository,
                categoryRepository,
                YearMonth.now().toString()
        );
    }

    OverviewViewModel(
            AccountRepository accountRepository,
            AnalyticsRepository analyticsRepository,
            TransactionRepository transactionRepository,
            BudgetRepository budgetRepository,
            CategoryRepository categoryRepository,
            String currentMonth
    ) {
        this.accountRepository = accountRepository;
        this.analyticsRepository = analyticsRepository;
        this.transactionRepository = transactionRepository;
        this.budgetRepository = budgetRepository;
        this.categoryRepository = categoryRepository;
        this.currentMonth = currentMonth;
        this.selectedPeriod.setValue(currentMonth);
        this.availableMonths.setValue(Collections.singletonList(currentMonth));
    }

    public String getCurrentMonth() {
        return currentMonth;
    }

    public LiveData<String> getSelectedPeriod() {
        return selectedPeriod;
    }

    public LiveData<List<String>> getAvailableMonths() {
        return availableMonths;
    }

    public LiveData<Boolean> getBalanceHidden() {
        return balanceHidden;
    }

    public LiveData<UiState<AccountsData>> getAccountsState() {
        return accountsState;
    }

    public LiveData<UiState<FinancialOverview>> getOverviewState() {
        return overviewState;
    }

    public LiveData<UiState<List<MonthlyComparison>>> getCashFlowState() {
        return cashFlowState;
    }

    public LiveData<UiState<List<CategoryExpense>>> getCategoriesState() {
        return categoriesState;
    }

    public LiveData<UiState<List<Transaction>>> getRecentTxState() {
        return recentTxState;
    }

    public LiveData<UiState<BudgetList>> getBudgetsState() {
        return budgetsState;
    }

    public LiveData<List<Category>> getCategoriesCatalog() {
        return categoriesCatalog;
    }

    public boolean hasLoadedAnyState() {
        return accountsState.getValue() != null || overviewState.getValue() != null;
    }

    public void restoreStateWithoutReload(String savedPeriod, boolean savedHidden) {
        if (savedPeriod != null && !savedPeriod.trim().isEmpty()) {
            selectedPeriod.setValue(savedPeriod.trim());
            mergeAvailableMonths(availableMonths.getValue());
        }
        balanceHidden.setValue(savedHidden);
    }

    public void toggleBalanceHidden() {
        Boolean current = balanceHidden.getValue();
        balanceHidden.setValue(current == null || !current);
    }

    public void loadAll() {
        cancelAll();
        final long gGen = ++globalGeneration;
        final long pGen = ++periodGeneration;
        final String period = getEffectivePeriod();

        loadAvailableMonths(gGen);
        loadCategoryCatalog(gGen);
        loadAccountsInternal(gGen);
        loadCashFlowInternal(gGen);
        loadRecentTxInternal(gGen);
        loadPeriodScopedInternal(pGen, period);
    }

    public void selectPeriod(String period) {
        if (period == null || period.trim().isEmpty()) {
            return;
        }
        String normalized = period.trim();
        if (normalized.equals(selectedPeriod.getValue())) {
            return;
        }
        selectedPeriod.setValue(normalized);
        mergeAvailableMonths(availableMonths.getValue());
        cancelPeriodScoped();
        final long pGen = ++periodGeneration;
        loadPeriodScopedInternal(pGen, normalized);
    }

    public void shiftPeriod(int delta) {
        List<String> months = availableMonths.getValue();
        if (months == null || months.isEmpty()) {
            return;
        }
        String current = getEffectivePeriod();
        int idx = months.indexOf(current);
        if (idx < 0) {
            return;
        }
        int target = idx + delta;
        if (target >= 0 && target < months.size()) {
            selectPeriod(months.get(target));
        }
    }

    public void retryAccounts() {
        cancelHandle(accountsHandle);
        accountsHandle = null;
        loadAccountsInternal(globalGeneration);
    }

    public void retryOverview() {
        cancelHandle(overviewHandle);
        overviewHandle = null;
        loadOverviewInternal(periodGeneration, getEffectivePeriod());
    }

    public void retryCashFlow() {
        cancelHandle(cashFlowHandle);
        cashFlowHandle = null;
        loadCashFlowInternal(globalGeneration);
    }

    public void retryCategories() {
        cancelHandle(categoriesHandle);
        categoriesHandle = null;
        loadCategoriesInternal(periodGeneration, getEffectivePeriod());
    }

    public void retryRecentTransactions() {
        cancelHandle(recentTxHandle);
        recentTxHandle = null;
        loadRecentTxInternal(globalGeneration);
    }

    public void retryBudgets() {
        cancelHandle(budgetsHandle);
        budgetsHandle = null;
        loadBudgetsInternal(periodGeneration, getEffectivePeriod());
    }

    private String getEffectivePeriod() {
        String value = selectedPeriod.getValue();
        return value != null && !value.trim().isEmpty() ? value : currentMonth;
    }

    private void loadPeriodScopedInternal(long pGen, String period) {
        loadOverviewInternal(pGen, period);
        loadCategoriesInternal(pGen, period);
        loadBudgetsInternal(pGen, period);
    }

    private void loadAvailableMonths(long gGen) {
        monthsHandle = analyticsRepository.getAvailableMonths(new ResultCallback<List<String>>() {
            @Override
            public void onSuccess(List<String> data) {
                if (gGen != globalGeneration) {
                    return;
                }
                mergeAvailableMonths(data);
            }

            @Override
            public void onError(ApiError error) {
                // Keep at least currentMonth in availableMonths on failure.
            }
        });
    }

    private void mergeAvailableMonths(List<String> remoteMonths) {
        TreeSet<String> sorted = new TreeSet<>();
        if (remoteMonths != null) {
            for (String m : remoteMonths) {
                if (m != null && !m.trim().isEmpty()) {
                    sorted.add(m.trim());
                }
            }
        }
        sorted.add(currentMonth);
        String selected = selectedPeriod.getValue();
        if (selected != null && !selected.trim().isEmpty()) {
            sorted.add(selected.trim());
        }
        availableMonths.setValue(Collections.unmodifiableList(new ArrayList<>(sorted)));
    }

    private void loadCategoryCatalog(long gGen) {
        catalogHandle = categoryRepository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                if (gGen != globalGeneration) {
                    return;
                }
                categoriesCatalog.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                // Non-fatal: UI falls back gracefully when category name is unavailable.
            }
        });
    }

    private void loadAccountsInternal(long gGen) {
        accountsState.setValue(UiState.loading());
        accountsHandle = accountRepository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
                if (gGen != globalGeneration) {
                    return;
                }
                List<Account> list = data != null ? data : Collections.emptyList();
                if (list.isEmpty()) {
                    accountsState.setValue(UiState.empty());
                    return;
                }
                Long total = safeSumBalances(list);
                accountsState.setValue(UiState.success(new AccountsData(list, total, total == null)));
            }

            @Override
            public void onError(ApiError error) {
                if (gGen != globalGeneration) {
                    return;
                }
                accountsState.setValue(UiState.error(error.getMessage()));
            }
        });
    }

    private void loadOverviewInternal(long pGen, String period) {
        overviewState.setValue(UiState.loading());
        overviewHandle = analyticsRepository.getOverview(period, new ResultCallback<FinancialOverview>() {
            @Override
            public void onSuccess(FinancialOverview data) {
                if (pGen != periodGeneration) {
                    return;
                }
                if (data == null) {
                    overviewState.setValue(UiState.empty());
                } else {
                    overviewState.setValue(UiState.success(data));
                }
            }

            @Override
            public void onError(ApiError error) {
                if (pGen != periodGeneration) {
                    return;
                }
                overviewState.setValue(UiState.error(error.getMessage()));
            }
        });
    }

    private void loadCashFlowInternal(long gGen) {
        cashFlowState.setValue(UiState.loading());
        cashFlowHandle = analyticsRepository.getMonthlyComparison(
                AnalyticsRepository.TIMEFRAME_6M,
                new ResultCallback<List<MonthlyComparison>>() {
                    @Override
                    public void onSuccess(List<MonthlyComparison> data) {
                        if (gGen != globalGeneration) {
                            return;
                        }
                        List<MonthlyComparison> list = data != null ? data : Collections.emptyList();
                        if (list.isEmpty()) {
                            cashFlowState.setValue(UiState.empty());
                        } else {
                            cashFlowState.setValue(UiState.success(list));
                        }
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (gGen != globalGeneration) {
                            return;
                        }
                        cashFlowState.setValue(UiState.error(error.getMessage()));
                    }
                }
        );
    }

    private void loadCategoriesInternal(long pGen, String period) {
        categoriesState.setValue(UiState.loading());
        categoriesHandle = analyticsRepository.getCategoryExpenses(
                period,
                new ResultCallback<List<CategoryExpense>>() {
                    @Override
                    public void onSuccess(List<CategoryExpense> data) {
                        if (pGen != periodGeneration) {
                            return;
                        }
                        List<CategoryExpense> list = data != null ? data : Collections.emptyList();
                        if (list.isEmpty()) {
                            categoriesState.setValue(UiState.empty());
                        } else {
                            categoriesState.setValue(UiState.success(list));
                        }
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (pGen != periodGeneration) {
                            return;
                        }
                        categoriesState.setValue(UiState.error(error.getMessage()));
                    }
                }
        );
    }

    private void loadRecentTxInternal(long gGen) {
        recentTxState.setValue(UiState.loading());
        recentTxHandle = transactionRepository.listTransactions(
                null,
                null,
                null,
                null,
                null,
                null,
                0,
                5,
                TransactionRepository.DEFAULT_SORT,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
                        if (gGen != globalGeneration) {
                            return;
                        }
                        List<Transaction> items = data != null ? data.getItems() : Collections.emptyList();
                        if (items.isEmpty()) {
                            recentTxState.setValue(UiState.empty());
                        } else {
                            recentTxState.setValue(UiState.success(items));
                        }
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (gGen != globalGeneration) {
                            return;
                        }
                        recentTxState.setValue(UiState.error(error.getMessage()));
                    }
                }
        );
    }

    private void loadBudgetsInternal(long pGen, String period) {
        budgetsState.setValue(UiState.loading());
        budgetsHandle = budgetRepository.listBudgets(period, new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList data) {
                if (pGen != periodGeneration) {
                    return;
                }
                if (data == null || data.getItems().isEmpty()) {
                    budgetsState.setValue(UiState.empty());
                } else {
                    budgetsState.setValue(UiState.success(data));
                }
            }

            @Override
            public void onError(ApiError error) {
                if (pGen != periodGeneration) {
                    return;
                }
                budgetsState.setValue(UiState.error(error.getMessage()));
            }
        });
    }

    static Long safeSumBalances(List<Account> accounts) {
        long total = 0L;
        for (Account account : accounts) {
            try {
                total = Math.addExact(total, account.getBalancePaise());
            } catch (ArithmeticException ex) {
                return null;
            }
        }
        return total;
    }

    private void cancelPeriodScoped() {
        cancelHandle(overviewHandle);
        cancelHandle(categoriesHandle);
        cancelHandle(budgetsHandle);
        overviewHandle = null;
        categoriesHandle = null;
        budgetsHandle = null;
    }

    private void cancelAll() {
        cancelHandle(monthsHandle);
        cancelHandle(catalogHandle);
        cancelHandle(accountsHandle);
        cancelHandle(cashFlowHandle);
        cancelHandle(recentTxHandle);
        monthsHandle = null;
        catalogHandle = null;
        accountsHandle = null;
        cashFlowHandle = null;
        recentTxHandle = null;
        cancelPeriodScoped();
    }

    private static void cancelHandle(RequestHandle handle) {
        if (handle != null) {
            handle.cancel();
        }
    }

    @Override
    protected void onCleared() {
        globalGeneration++;
        periodGeneration++;
        cancelAll();
        super.onCleared();
    }
}
