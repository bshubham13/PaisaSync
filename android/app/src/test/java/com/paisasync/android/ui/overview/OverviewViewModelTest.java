package com.paisasync.android.ui.overview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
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
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.BudgetSummary;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class OverviewViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AccountRepository accountRepository;
    private AnalyticsRepository analyticsRepository;
    private TransactionRepository transactionRepository;
    private BudgetRepository budgetRepository;
    private CategoryRepository categoryRepository;
    private OverviewViewModel viewModel;

    @Before
    public void setUp() {
        accountRepository = mock(AccountRepository.class);
        analyticsRepository = mock(AnalyticsRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        budgetRepository = mock(BudgetRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        viewModel = new OverviewViewModel(
                accountRepository,
                analyticsRepository,
                transactionRepository,
                budgetRepository,
                categoryRepository,
                "2026-12"
        );
    }

    @Test
    public void defaultsToCurrentMonthAndVisibleBalance() {
        assertEquals("2026-12", viewModel.getSelectedPeriod().getValue());
        assertEquals(Collections.singletonList("2026-12"), viewModel.getAvailableMonths().getValue());
        assertEquals(Boolean.FALSE, viewModel.getBalanceHidden().getValue());
    }

    @Test
    public void safeSumBalancesDetectsOverflow() {
        List<Account> normal = Arrays.asList(
                new Account("1", "A", "bank", 0L, 10000L, 1L),
                new Account("2", "B", "cash", 0L, 2500L, 1L)
        );
        assertEquals(Long.valueOf(12500L), OverviewViewModel.safeSumBalances(normal));

        List<Account> overflow = Arrays.asList(
                new Account("1", "A", "bank", 0L, Long.MAX_VALUE, 1L),
                new Account("2", "B", "cash", 0L, 1L, 1L)
        );
        assertNull(OverviewViewModel.safeSumBalances(overflow));
    }

    @Test
    public void loadAllPopulatesSectionsAndFlagsBalanceOverflow() {
        stubAllDefaults("2026-12", Arrays.asList("2026-10", "2026-11"), Arrays.asList(
                new Account("1", "A", "bank", 0L, Long.MAX_VALUE, 1L),
                new Account("2", "B", "cash", 0L, 10L, 1L)
        ));

        viewModel.loadAll();

        UiState<OverviewViewModel.AccountsData> accState = viewModel.getAccountsState().getValue();
        assertNotNull(accState);
        assertEquals(UiState.Status.SUCCESS, accState.getStatus());
        assertTrue(accState.getData().isTotalBalanceOverflow());
        assertNull(accState.getData().getTotalBalancePaise());

        assertEquals(Arrays.asList("2026-10", "2026-11", "2026-12"), viewModel.getAvailableMonths().getValue());
        assertEquals(UiState.Status.SUCCESS, viewModel.getOverviewState().getValue().getStatus());
        assertEquals(UiState.Status.SUCCESS, viewModel.getCashFlowState().getValue().getStatus());
        assertEquals(UiState.Status.SUCCESS, viewModel.getCategoriesState().getValue().getStatus());
        assertEquals(UiState.Status.SUCCESS, viewModel.getRecentTxState().getValue().getStatus());
        assertEquals(UiState.Status.SUCCESS, viewModel.getBudgetsState().getValue().getStatus());
    }

    @Test
    public void toggleBalanceHiddenFlipsState() {
        assertFalse(Boolean.TRUE.equals(viewModel.getBalanceHidden().getValue()));
        viewModel.toggleBalanceHidden();
        assertTrue(Boolean.TRUE.equals(viewModel.getBalanceHidden().getValue()));
        viewModel.toggleBalanceHidden();
        assertFalse(Boolean.TRUE.equals(viewModel.getBalanceHidden().getValue()));
    }

    @Test
    public void selectPeriodCancelsStaleRequestsAndIgnoresOldResponses() {
        stubAllDefaults("2026-12", Arrays.asList("2026-11", "2026-12"), Collections.singletonList(
                new Account("1", "Main", "bank", 0L, 50000L, 1L)
        ));
        viewModel.loadAll();

        RequestHandle staleOverviewHandle = mock(RequestHandle.class);
        AtomicReference<ResultCallback<FinancialOverview>> staleCallback = new AtomicReference<>();
        doAnswer(invocation -> {
            staleCallback.set(invocation.getArgument(1));
            return staleOverviewHandle;
        }).when(analyticsRepository).getOverview(eq("2026-11"), any());

        doAnswer(invocation -> {
            ResultCallback<List<CategoryExpense>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(analyticsRepository).getCategoryExpenses(eq("2026-11"), any());

        doAnswer(invocation -> {
            ResultCallback<BudgetList> cb = invocation.getArgument(1);
            cb.onSuccess(new BudgetList(Collections.emptyList(), new BudgetSummary(0L, 0L, 0L, 0.0, 0, 0)));
            return null;
        }).when(budgetRepository).listBudgets(eq("2026-11"), any());

        viewModel.shiftPeriod(-1);
        assertEquals("2026-11", viewModel.getSelectedPeriod().getValue());

        // Switch back to 2026-12 before 2026-11 overview completes.
        viewModel.selectPeriod("2026-12");
        assertEquals("2026-12", viewModel.getSelectedPeriod().getValue());
        verify(staleOverviewHandle).cancel();

        // Deliver stale 2026-11 response; 2026-12 overview must remain intact.
        staleCallback.get().onSuccess(new FinancialOverview(999L, 888L, 111L, 10.0, 9L));
        assertEquals(10000L, viewModel.getOverviewState().getValue().getData().getIncomePaise());
    }

    @Test
    public void sectionErrorLeavesOtherSectionsSuccessful() {
        stubAllDefaults("2026-12", Collections.singletonList("2026-12"), Collections.singletonList(
                new Account("1", "Main", "bank", 0L, 25000L, 2L)
        ));
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onError(new ApiError(500, "Server Error", "Overview failed", "internal-error", null));
            return null;
        }).when(analyticsRepository).getOverview(eq("2026-12"), any());

        viewModel.loadAll();

        assertEquals(UiState.Status.ERROR, viewModel.getOverviewState().getValue().getStatus());
        assertEquals("Overview failed", viewModel.getOverviewState().getValue().getErrorMessage());
        assertEquals(UiState.Status.SUCCESS, viewModel.getAccountsState().getValue().getStatus());
        assertEquals(UiState.Status.SUCCESS, viewModel.getCashFlowState().getValue().getStatus());
        assertEquals(UiState.Status.SUCCESS, viewModel.getRecentTxState().getValue().getStatus());
    }

    @Test
    public void onClearedCancelsActiveHandles() {
        RequestHandle accHandle = mock(RequestHandle.class);
        RequestHandle ovHandle = mock(RequestHandle.class);
        doAnswer(invocation -> accHandle).when(accountRepository).listAccounts(any());
        doAnswer(invocation -> ovHandle).when(analyticsRepository).getOverview(eq("2026-12"), any());

        viewModel.loadAll();
        viewModel.onCleared();

        verify(accHandle).cancel();
        verify(ovHandle).cancel();
    }

    private void stubAllDefaults(String period, List<String> months, List<Account> accounts) {
        doAnswer(invocation -> {
            ResultCallback<List<String>> cb = invocation.getArgument(0);
            cb.onSuccess(months);
            return null;
        }).when(analyticsRepository).getAvailableMonths(any());

        doAnswer(invocation -> {
            ResultCallback<List<Category>> cb = invocation.getArgument(2);
            cb.onSuccess(Collections.singletonList(
                    new Category("cat-1", "FOOD", "Food", "expense", true, false, "utensils", "amber", true)
            ));
            return null;
        }).when(categoryRepository).listCategories(any(), anyBoolean(), any());

        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onSuccess(accounts);
            return null;
        }).when(accountRepository).listAccounts(any());

        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onSuccess(new FinancialOverview(10000L, 4000L, 6000L, 60.0, 3L));
            return null;
        }).when(analyticsRepository).getOverview(eq(period), any());

        doAnswer(invocation -> {
            ResultCallback<List<MonthlyComparison>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.singletonList(
                    new MonthlyComparison("2026-12", "Dec", 10000L, 4000L, 6000L)
            ));
            return null;
        }).when(analyticsRepository).getMonthlyComparison(eq(AnalyticsRepository.TIMEFRAME_6M), any());

        doAnswer(invocation -> {
            ResultCallback<List<CategoryExpense>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.singletonList(
                    new CategoryExpense("cat-1", "Food", 4000L, 100.0, 2L)
            ));
            return null;
        }).when(analyticsRepository).getCategoryExpenses(eq(period), any());

        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Collections.singletonList(new Transaction(
                            "tx-1", Transaction.EXPENSE, Transaction.LEGACY_DEBIT, 1500L,
                            "Cafe", "2026-12-01", "cat-1", "1", null, null, null
                    )),
                    0, 5, 1L, 1, false, false
            ));
            return null;
        }).when(transactionRepository).listTransactions(
                any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()
        );

        doAnswer(invocation -> {
            ResultCallback<BudgetList> cb = invocation.getArgument(1);
            cb.onSuccess(new BudgetList(
                    Collections.singletonList(new Budget(
                            "b-1", period, "cat-1", 10000L, 4000L, 6000L, 40.0, Budget.STATUS_ON_TRACK, 2L
                    )),
                    new BudgetSummary(10000L, 4000L, 6000L, 40.0, 0, 0)
            ));
            return null;
        }).when(budgetRepository).listBudgets(eq(period), any());
    }
}
