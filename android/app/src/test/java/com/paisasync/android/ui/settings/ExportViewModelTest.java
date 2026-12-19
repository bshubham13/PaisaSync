package com.paisasync.android.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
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
import com.paisasync.android.ui.settings.ExportViewModel.ExportAction;
import com.paisasync.android.ui.settings.ExportViewModel.ExportPayload;
import com.paisasync.android.ui.settings.ExportViewModel.Status;
import com.paisasync.android.ui.settings.ExportViewModel.UiState;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class ExportViewModelTest {

    @Rule
    public final InstantTaskExecutorRule instantTaskRule = new InstantTaskExecutorRule();

    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private BudgetRepository budgetRepository;
    private TransactionRepository transactionRepository;
    private ExportViewModel viewModel;

    @Before
    public void setUp() {
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        budgetRepository = mock(BudgetRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        viewModel = new ExportViewModel(
                accountRepository,
                categoryRepository,
                budgetRepository,
                transactionRepository,
                Runnable::run
        );
    }

    @Test
    public void invalidDateRange_setsErrorWithoutCallingApis() {
        viewModel.startExport(
                ExportScope.TRANSACTIONS,
                ExportFormat.CSV,
                "2026-12-20",
                "2026-12-01",
                ExportAction.SAVE
        );

        UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(Status.ERROR, state.getStatus());
        assertEquals("From date must not be after To date.", state.getMessage());
        verify(categoryRepository, never()).listCategories(any(), eq(true), any());
    }

    @Test
    public void completeCsvExport_fetchesAllEndpointsAndAppliesDateRangeOnlyToTransactions() {
        Category cat = new Category("cat-1", "food", "Food", "expense", true, true, "tag", "pos", true);
        Account acc = new Account("acc-1", "Bank", "bank", 1000L, 4500L, 1L);
        Budget budget = new Budget("b-1", "2026-12", "cat-1", 50000L, 5500L, 44500L, 11.0, "on_track", 1L);
        Transaction tx = new Transaction(
                "tx-1", Transaction.EXPENSE, Transaction.LEGACY_DEBIT, 5500L,
                "100% Organic", "2026-12-10", "cat-1", "acc-1", null, null, null);

        doAnswer(inv -> {
            ResultCallback<java.util.List<Category>> cb = inv.getArgument(2);
            cb.onSuccess(Collections.singletonList(cat));
            return mock(RequestHandle.class);
        }).when(categoryRepository).listCategories(isNull(), eq(true), any());

        doAnswer(inv -> {
            ResultCallback<java.util.List<Account>> cb = inv.getArgument(0);
            cb.onSuccess(Collections.singletonList(acc));
            return mock(RequestHandle.class);
        }).when(accountRepository).listAccounts(any());

        doAnswer(inv -> {
            ResultCallback<BudgetList> cb = inv.getArgument(1);
            cb.onSuccess(new BudgetList(Collections.singletonList(budget), null));
            return mock(RequestHandle.class);
        }).when(budgetRepository).listBudgets(isNull(), any());

        doAnswer(inv -> {
            ResultCallback<TransactionPage> cb = inv.getArgument(9);
            cb.onSuccess(new TransactionPage(Collections.singletonList(tx), 0, 100, 1L, 1, false, false));
            return mock(RequestHandle.class);
        }).when(transactionRepository).listTransactions(
                isNull(), isNull(), isNull(), eq("2026-12-01"), eq("2026-12-31"),
                isNull(), eq(0), eq(100), eq(TransactionRepository.DEFAULT_SORT), any());

        viewModel.startExport(
                ExportScope.COMPLETE,
                ExportFormat.CSV,
                "2026-12-01",
                "2026-12-31",
                ExportAction.SAVE
        );

        UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(Status.SUCCESS, state.getStatus());
        ExportPayload payload = state.getPayload();
        assertNotNull(payload);
        assertEquals("application/zip", payload.getMimeType());
        assertTrue(payload.getFileName().startsWith("paisasync-complete-"));
        assertTrue(payload.getFileName().endsWith(".zip"));
    }

    @Test
    public void multiPageTransactions_deduplicatesAndVerifiesTotalElements() {
        Category cat = new Category("cat-1", "food", "Food", "expense", true, false, "tag", "pos", true);
        Account acc = new Account("acc-1", "Bank", "bank", 1000L, 4500L, 2L);
        Transaction tx1 = new Transaction(
                "tx-1", Transaction.EXPENSE, Transaction.LEGACY_DEBIT, 1000L,
                "A", "2026-12-10", "cat-1", "acc-1", null, null, null);
        Transaction tx2 = new Transaction(
                "tx-2", Transaction.INCOME, Transaction.LEGACY_CREDIT, 2000L,
                "B", "2026-12-09", "cat-1", "acc-1", null, null, null);

        doAnswer(inv -> {
            ((ResultCallback<java.util.List<Category>>) inv.getArgument(2))
                    .onSuccess(Collections.singletonList(cat));
            return mock(RequestHandle.class);
        }).when(categoryRepository).listCategories(isNull(), eq(true), any());

        doAnswer(inv -> {
            ((ResultCallback<java.util.List<Account>>) inv.getArgument(0))
                    .onSuccess(Collections.singletonList(acc));
            return mock(RequestHandle.class);
        }).when(accountRepository).listAccounts(any());

        doAnswer(inv -> {
            ((ResultCallback<TransactionPage>) inv.getArgument(9))
                    .onSuccess(new TransactionPage(Collections.singletonList(tx1), 0, 100, 2L, 2, true, false));
            return mock(RequestHandle.class);
        }).when(transactionRepository).listTransactions(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), eq(0), eq(100), eq(TransactionRepository.DEFAULT_SORT), any());

        doAnswer(inv -> {
            // Includes duplicate tx1 plus tx2? Wait: if totalElements is 2, unique items must be 2.
            ((ResultCallback<TransactionPage>) inv.getArgument(9))
                    .onSuccess(new TransactionPage(Arrays.asList(tx1, tx2), 1, 100, 2L, 2, false, true));
            return mock(RequestHandle.class);
        }).when(transactionRepository).listTransactions(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), eq(1), eq(100), eq(TransactionRepository.DEFAULT_SORT), any());

        viewModel.startExport(ExportScope.TRANSACTIONS, ExportFormat.JSON, null, null, ExportAction.SHARE);

        UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(Status.SUCCESS, state.getStatus());
        ExportPayload payload = state.getPayload();
        assertNotNull(payload);
        JsonObject root = new Gson().fromJson(
                new String(payload.getBytes(), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(2, root.getAsJsonArray("transactions").size());
    }

    @Test
    public void multiPageTransactions_totalElementsMismatch_abortsWithError() {
        Category cat = new Category("cat-1", "food", "Food", "expense", true, false, "tag", "pos", true);
        Account acc = new Account("acc-1", "Bank", "bank", 1000L, 4500L, 2L);
        Transaction tx1 = new Transaction(
                "tx-1", Transaction.EXPENSE, Transaction.LEGACY_DEBIT, 1000L,
                "A", "2026-12-10", "cat-1", "acc-1", null, null, null);

        doAnswer(inv -> {
            ((ResultCallback<java.util.List<Category>>) inv.getArgument(2))
                    .onSuccess(Collections.singletonList(cat));
            return mock(RequestHandle.class);
        }).when(categoryRepository).listCategories(isNull(), eq(true), any());

        doAnswer(inv -> {
            ((ResultCallback<java.util.List<Account>>) inv.getArgument(0))
                    .onSuccess(Collections.singletonList(acc));
            return mock(RequestHandle.class);
        }).when(accountRepository).listAccounts(any());

        doAnswer(inv -> {
            ((ResultCallback<TransactionPage>) inv.getArgument(9))
                    .onSuccess(new TransactionPage(Collections.singletonList(tx1), 0, 100, 3L, 1, false, false));
            return mock(RequestHandle.class);
        }).when(transactionRepository).listTransactions(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), eq(0), eq(100), eq(TransactionRepository.DEFAULT_SORT), any());

        viewModel.startExport(ExportScope.TRANSACTIONS, ExportFormat.CSV, null, null, ExportAction.SAVE);

        UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(Status.ERROR, state.getStatus());
        assertNull(state.getPayload());
        assertTrue(state.getMessage().contains("Data changed during export"));
    }

    @Test
    public void apiFailure_abortsExportWithErrorState() {
        doAnswer(inv -> {
            ((ResultCallback<java.util.List<Account>>) inv.getArgument(0))
                    .onError(new ApiError(500, "Server Error", "Backend unavailable", "server-error", null));
            return mock(RequestHandle.class);
        }).when(accountRepository).listAccounts(any());

        viewModel.startExport(ExportScope.ACCOUNTS, ExportFormat.CSV, null, null, ExportAction.SAVE);

        UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(Status.ERROR, state.getStatus());
        assertEquals("Backend unavailable", state.getMessage());
    }

    @Test
    public void onCleared_cancelsActiveRequestHandle() {
        RequestHandle handle = mock(RequestHandle.class);
        doAnswer(inv -> handle).when(accountRepository).listAccounts(any());

        viewModel.startExport(ExportScope.ACCOUNTS, ExportFormat.JSON, null, null, ExportAction.SAVE);
        viewModel.onCleared();

        verify(handle).cancel();
    }
}
