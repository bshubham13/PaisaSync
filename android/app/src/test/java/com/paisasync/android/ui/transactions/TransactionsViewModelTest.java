package com.paisasync.android.ui.transactions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.mapper.TransactionMapper;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class TransactionsViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private TransactionRepository txRepository;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private AnalyticsRepository analyticsRepository;
    private TransactionsViewModel viewModel;

    @Before
    public void setUp() {
        txRepository = mock(TransactionRepository.class);
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        analyticsRepository = mock(AnalyticsRepository.class);
        viewModel = new TransactionsViewModel(
                txRepository,
                accountRepository,
                categoryRepository,
                analyticsRepository
        );
    }

    @Test
    public void refreshAllLoadsTransactionsAccountsAndArchivedCategories() {
        Transaction tx = sampleTx("tx-1", Transaction.EXPENSE, 5000L);
        stubTxPage(0, Collections.singletonList(tx), false);
        stubAccounts(Collections.singletonList(new Account("a1", "HDFC", "bank", 0L, 10000L, 1L)));
        stubCategories(Collections.singletonList(
                new Category("c1", null, "Old", "expense", false, true, "banknote", "", true)
        ));

        viewModel.refreshAll();

        UiState<List<Transaction>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(1, state.getData().size());
        assertEquals(1, viewModel.getAccounts().getValue().size());
        assertEquals(1, viewModel.getCategories().getValue().size());
        verify(categoryRepository).listCategories(isNull(), eq(true), any());
    }

    @Test
    public void loadNextPageAppendsDeduplicatingAndStopsWhenHasNextIsFalse() {
        Transaction tx1 = sampleTx("tx-1", Transaction.EXPENSE, 1000L);
        Transaction tx2 = sampleTx("tx-2", Transaction.INCOME, 2000L);
        Transaction tx3 = sampleTx("tx-3", Transaction.TRANSFER, 3000L);

        doAnswer(invocation -> {
            int page = invocation.getArgument(6);
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            if (page == 0) {
                cb.onSuccess(new TransactionPage(Arrays.asList(tx1, tx2), 0, 2, 3, 2, true, false));
            } else {
                cb.onSuccess(new TransactionPage(Arrays.asList(tx2, tx3), 1, 2, 3, 2, false, true));
            }
            return null;
        }).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()
        );

        viewModel.loadFirstPage();
        assertTrue(Boolean.TRUE.equals(viewModel.getHasNext().getValue()));
        assertEquals(2, viewModel.getState().getValue().getData().size());

        viewModel.loadNextPage();
        assertFalse(Boolean.TRUE.equals(viewModel.getHasNext().getValue()));
        assertEquals(3, viewModel.getState().getValue().getData().size());

        // Calling again when hasNext == false must not trigger a third network request.
        viewModel.loadNextPage();
        verify(txRepository, times(2)).listTransactions(
                any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()
        );
    }

    @Test
    public void createUpdateDeleteEachRefreshTransactionsAccountsAndCategories() {
        Transaction tx = sampleTx("tx-1", Transaction.LOAN_RECEIVED, 50000L);
        TransactionRequestDto req = TransactionMapper.toRequestDto(
                Transaction.LOAN_RECEIVED, 50000L, "Loan", "2026-12-01",
                null, "a1", null, null, null
        );
        stubTxPage(0, Collections.singletonList(tx), false);
        stubAccounts(Collections.emptyList());
        stubCategories(Collections.emptyList());

        doAnswer(invocation -> {
            ResultCallback<Transaction> cb = invocation.getArgument(1);
            cb.onSuccess(tx);
            return null;
        }).when(txRepository).createTransaction(eq(req), any());

        doAnswer(invocation -> {
            ResultCallback<Transaction> cb = invocation.getArgument(2);
            cb.onSuccess(tx);
            return null;
        }).when(txRepository).updateTransaction(eq("tx-1"), eq(req), any());

        doAnswer(invocation -> {
            ResultCallback<Void> cb = invocation.getArgument(1);
            cb.onSuccess(null);
            return null;
        }).when(txRepository).deleteTransaction(eq("tx-1"), any());

        viewModel.createTransaction(req);
        viewModel.updateTransaction("tx-1", req);
        viewModel.deleteTransaction(tx);

        verify(txRepository, times(3)).listTransactions(
                any(), any(), any(), any(), any(), any(), eq(0), anyInt(), any(), any()
        );
        verify(accountRepository, times(3)).listAccounts(any());
        verify(categoryRepository, times(3)).listCategories(isNull(), eq(true), any());
    }

    @Test
    public void filterChangeCancelsStaleLoadAndIgnoresLateResponse() {
        List<ResultCallback<TransactionPage>> callbacks = new ArrayList<>();
        RequestHandle firstHandle = mock(RequestHandle.class);
        RequestHandle secondHandle = mock(RequestHandle.class);

        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(9));
            return callbacks.size() == 1 ? firstHandle : secondHandle;
        }).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()
        );

        viewModel.loadFirstPage();
        viewModel.setClassificationFilter(Transaction.TRANSFER);

        verify(firstHandle, times(1)).cancel();

        callbacks.get(1).onSuccess(new TransactionPage(
                Collections.singletonList(sampleTx("new", Transaction.TRANSFER, 500L)),
                0, 20, 1, 1, false, false
        ));
        callbacks.get(0).onSuccess(new TransactionPage(
                Collections.singletonList(sampleTx("old", Transaction.EXPENSE, 999L)),
                0, 20, 1, 1, false, false
        ));

        UiState<List<Transaction>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals("new", state.getData().get(0).getId());
        assertEquals(Transaction.TRANSFER, state.getData().get(0).getClassification());
    }

    @Test
    public void failedMutationSurfacesErrorWithoutReloading() {
        TransactionRequestDto req = TransactionMapper.toRequestDto(
                Transaction.TRANSFER, 1000L, null, "2026-12-01",
                null, null, "a1", "a1", null
        );
        doAnswer(invocation -> {
            ResultCallback<Transaction> cb = invocation.getArgument(1);
            cb.onError(new ApiError(400, "Bad Request", "Source and destination accounts must be distinct", "same-account-transfer", null));
            return null;
        }).when(txRepository).createTransaction(eq(req), any());

        viewModel.createTransaction(req);

        assertEquals("Source and destination accounts must be distinct", viewModel.getMessage().getValue());
        verify(accountRepository, times(0)).listAccounts(any());
        verify(categoryRepository, times(0)).listCategories(any(), any(Boolean.class), any());
    }

    @Test
    public void onClearedCancelsAllActiveHandles() {
        RequestHandle txHandle = mock(RequestHandle.class);
        RequestHandle accHandle = mock(RequestHandle.class);
        RequestHandle catHandle = mock(RequestHandle.class);

        doAnswer(invocation -> txHandle).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()
        );
        doAnswer(invocation -> accHandle).when(accountRepository).listAccounts(any());
        doAnswer(invocation -> catHandle).when(categoryRepository).listCategories(isNull(), eq(true), any());

        viewModel.refreshAll();
        viewModel.onCleared();

        verify(txHandle, times(1)).cancel();
        verify(accHandle, times(1)).cancel();
        verify(catHandle, times(1)).cancel();
    }

    @Test
    public void duplicateCreateTransactionIsIgnoredWhileMutationInFlight() {
        TransactionRequestDto req = TransactionMapper.toRequestDto(
                Transaction.EXPENSE, 1000L, "Tea", "2026-12-01",
                "c1", "a1", null, null, null
        );
        List<ResultCallback<Transaction>> callbacks = new ArrayList<>();
        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(1));
            return null;
        }).when(txRepository).createTransaction(eq(req), any());

        viewModel.createTransaction(req);
        viewModel.createTransaction(req);

        assertEquals(1, callbacks.size());
        assertTrue(viewModel.isMutationInProgress());

        callbacks.get(0).onError(new ApiError(500, "Error", "Failed", "server-error", null));
        assertFalse(viewModel.isMutationInProgress());
    }

    private void stubTxPage(int page, List<Transaction> items, boolean hasNext) {
        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(items, page, 20, items.size(), 1, hasNext, page > 0));
            return null;
        }).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), any(), eq(page), anyInt(), any(), any()
        );
    }

    private void stubAccounts(List<Account> list) {
        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onSuccess(list);
            return null;
        }).when(accountRepository).listAccounts(any());
    }

    private void stubCategories(List<Category> list) {
        doAnswer(invocation -> {
            ResultCallback<List<Category>> cb = invocation.getArgument(2);
            cb.onSuccess(list);
            return null;
        }).when(categoryRepository).listCategories(isNull(), eq(true), any());
    }

    private static Transaction sampleTx(String id, String cls, long paise) {
        return new Transaction(
                id,
                cls,
                Transaction.defaultLegacyTypeFor(cls),
                paise,
                "Test",
                "2026-12-01",
                Transaction.TRANSFER.equals(cls) || Transaction.LOAN_RECEIVED.equals(cls) ? null : "c1",
                Transaction.TRANSFER.equals(cls) ? null : "a1",
                Transaction.TRANSFER.equals(cls) ? "a1" : null,
                Transaction.TRANSFER.equals(cls) ? "a2" : null,
                null
        );
    }

    @Test
    public void searchQueryResetsToPageZeroAndCancelsStaleResponses() {
        RequestHandle firstSearchHandle = mock(RequestHandle.class);
        List<ResultCallback<TransactionPage>> firstCallbacks = new ArrayList<>();
        doAnswer(invocation -> {
            firstCallbacks.add(invocation.getArgument(9));
            return firstSearchHandle;
        }).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), eq("Org"), eq(0), anyInt(), any(), any()
        );

        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Collections.singletonList(sampleTx("tx-2", Transaction.EXPENSE, 1000L)),
                    0, 20, 1L, 1, false, false
            ));
            return null;
        }).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), eq("100%"), eq(0), anyInt(), any(), any()
        );

        viewModel.setSearchQuery("  Org  ");
        assertEquals("Org", viewModel.getCurrentSearchQuery());

        // Rapid change cancels previous search and ignores stale response
        viewModel.setSearchQuery("100%");
        verify(firstSearchHandle).cancel();
        assertEquals("100%", viewModel.getCurrentSearchQuery());

        firstCallbacks.get(0).onSuccess(new TransactionPage(
                Collections.singletonList(sampleTx("tx-old", Transaction.EXPENSE, 9999L)),
                0, 20, 1L, 1, false, false
        ));

        List<Transaction> items = viewModel.getState().getValue().getData();
        assertEquals(1, items.size());
        assertEquals("tx-2", items.get(0).getId());
    }

    @Test
    public void summaryMetricsUseOverviewWhenUnfilteredAndHidePartialTotalsWhenPaginated() {
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onSuccess(new FinancialOverview(50000L, 12000L, 38000L, 76.0, 10L));
            return null;
        }).when(analyticsRepository).getOverview(eq(AnalyticsRepository.TIMEFRAME_ALL), any());

        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Collections.singletonList(sampleTx("tx-1", Transaction.EXPENSE, 12000L)),
                    0, 20, 25L, 2, true, false
            ));
            return null;
        }).when(txRepository).listTransactions(
                isNull(), any(), any(), any(), any(), isNull(), eq(0), anyInt(), any(), any()
        );

        viewModel.refreshAll();
        TransactionsViewModel.SummaryMetrics unfiltered = viewModel.getSummaryMetrics().getValue();
        assertNotNull(unfiltered);
        assertEquals(25L, unfiltered.getTotalCount());
        assertEquals(Long.valueOf(50000L), unfiltered.getIncomePaise());
        assertEquals(Long.valueOf(12000L), unfiltered.getExpensesPaise());

        // Search with hasNext == true must NOT show partial-page income/expenses
        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Collections.singletonList(sampleTx("tx-1", Transaction.EXPENSE, 1000L)),
                    0, 20, 21L, 2, true, false
            ));
            return null;
        }).when(txRepository).listTransactions(
                isNull(), any(), any(), any(), any(), eq("Organic"), eq(0), anyInt(), any(), any()
        );
        viewModel.setSearchQuery("Organic");
        TransactionsViewModel.SummaryMetrics partial = viewModel.getSummaryMetrics().getValue();
        assertNotNull(partial);
        assertEquals(21L, partial.getTotalCount());
        assertNull(partial.getIncomePaise());
        assertNull(partial.getExpensesPaise());

        // Search with hasNext == false sums complete loadedItems and excludes TRANSFER/LOAN_RECEIVED
        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Arrays.asList(
                            sampleTx("tx-1", Transaction.EXPENSE, 1000L),
                            sampleTx("tx-2", Transaction.INCOME, 2500L),
                            sampleTx("tx-3", Transaction.TRANSFER, 9000L),
                            sampleTx("tx-4", Transaction.LOAN_RECEIVED, 8000L)
                    ),
                    0, 20, 4L, 1, false, false
            ));
            return null;
        }).when(txRepository).listTransactions(
                isNull(), any(), any(), any(), any(), eq("Complete"), eq(0), anyInt(), any(), any()
        );
        viewModel.setSearchQuery("Complete");
        TransactionsViewModel.SummaryMetrics complete = viewModel.getSummaryMetrics().getValue();
        assertNotNull(complete);
        assertEquals(4L, complete.getTotalCount());
        assertEquals(Long.valueOf(2500L), complete.getIncomePaise());
        assertEquals(Long.valueOf(1000L), complete.getExpensesPaise());

        // Transfer filter sets income & expenses to 0
        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(Collections.emptyList(), 0, 20, 0L, 0, false, false));
            return null;
        }).when(txRepository).listTransactions(
                eq(Transaction.TRANSFER), any(), any(), any(), any(), eq("Complete"), eq(0), anyInt(), any(), any()
        );
        viewModel.setClassificationFilter(Transaction.TRANSFER);
        TransactionsViewModel.SummaryMetrics transfer = viewModel.getSummaryMetrics().getValue();
        assertNotNull(transfer);
        assertEquals(Long.valueOf(0L), transfer.getIncomePaise());
        assertEquals(Long.valueOf(0L), transfer.getExpensesPaise());
    }

    @Test
    public void summaryMetricsClearedWhenLoadFirstPageFailsAndRestoredOnRetry() {
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onSuccess(new FinancialOverview(50000L, 12000L, 38000L, 76.0, 10L));
            return null;
        }).when(analyticsRepository).getOverview(eq(AnalyticsRepository.TIMEFRAME_ALL), any());

        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Collections.singletonList(sampleTx("tx-1", Transaction.EXPENSE, 12000L)),
                    0, 20, 1L, 1, false, false
            ));
            return null;
        }).when(txRepository).listTransactions(
                isNull(), any(), any(), any(), any(), isNull(), eq(0), anyInt(), any(), any()
        );

        viewModel.refreshAll();
        assertNotNull(viewModel.getSummaryMetrics().getValue());

        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onError(new ApiError(500, "Server Error", "Search failed", "server-error", null));
            return null;
        }).when(txRepository).listTransactions(
                isNull(), any(), any(), any(), any(), eq("fail"), eq(0), anyInt(), any(), any()
        );

        viewModel.setSearchQuery("fail");
        assertEquals(UiState.Status.ERROR, viewModel.getState().getValue().getStatus());
        assertNull(viewModel.getSummaryMetrics().getValue());

        // Retry succeeds and restores summary metrics
        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onSuccess(new TransactionPage(
                    Collections.singletonList(sampleTx("tx-2", Transaction.EXPENSE, 2000L)),
                    0, 20, 1L, 1, false, false
            ));
            return null;
        }).when(txRepository).listTransactions(
                isNull(), any(), any(), any(), any(), eq("fail"), eq(0), anyInt(), any(), any()
        );

        viewModel.refreshAll();
        TransactionsViewModel.SummaryMetrics retried = viewModel.getSummaryMetrics().getValue();
        assertNotNull(retried);
        assertEquals(1L, retried.getTotalCount());
        assertEquals(Long.valueOf(2000L), retried.getExpensesPaise());
    }

    @Test
    public void lateOverviewCallbackDoesNotRestoreSummaryMetricsAfterTransactionError() {
        List<ResultCallback<FinancialOverview>> overviewCallbacks = new ArrayList<>();
        doAnswer(invocation -> {
            overviewCallbacks.add(invocation.getArgument(1));
            return null;
        }).when(analyticsRepository).getOverview(eq(AnalyticsRepository.TIMEFRAME_ALL), any());

        doAnswer(invocation -> {
            ResultCallback<TransactionPage> cb = invocation.getArgument(9);
            cb.onError(new ApiError(500, "Server Error", "List failed", "server-error", null));
            return null;
        }).when(txRepository).listTransactions(
                any(), any(), any(), any(), any(), any(), eq(0), anyInt(), any(), any()
        );

        viewModel.refreshAll();
        assertEquals(UiState.Status.ERROR, viewModel.getState().getValue().getStatus());
        assertNull(viewModel.getSummaryMetrics().getValue());
        assertEquals(1, overviewCallbacks.size());

        // Late overview success arrives after listTransactions already entered ERROR
        overviewCallbacks.get(0).onSuccess(new FinancialOverview(50000L, 12000L, 38000L, 76.0, 10L));
        assertEquals(UiState.Status.ERROR, viewModel.getState().getValue().getStatus());
        assertNull(viewModel.getSummaryMetrics().getValue());
    }
}
