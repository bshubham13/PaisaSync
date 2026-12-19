package com.paisasync.android.ui.transactions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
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
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.data.repository.TransactionRepository;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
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
    private TransactionsViewModel viewModel;

    @Before
    public void setUp() {
        txRepository = mock(TransactionRepository.class);
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        viewModel = new TransactionsViewModel(txRepository, accountRepository, categoryRepository);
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
}
