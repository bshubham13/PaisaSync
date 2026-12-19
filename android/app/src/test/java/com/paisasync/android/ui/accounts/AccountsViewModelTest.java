package com.paisasync.android.ui.accounts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Account;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class AccountsViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AccountRepository repository;
    private AccountsViewModel viewModel;

    @Before
    public void setUp() {
        repository = mock(AccountRepository.class);
        viewModel = new AccountsViewModel(repository);
    }

    @Test
    public void loadAccountsEmitsSuccessWhenNonEmpty() {
        Account sample = new Account("id-1", "HDFC", "bank", 10000L, 15000L, 3L);
        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onSuccess(Collections.singletonList(sample));
            return null;
        }).when(repository).listAccounts(any());

        viewModel.loadAccounts();

        UiState<List<Account>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(1, state.getData().size());
        assertEquals(15000L, state.getData().get(0).getBalancePaise());
    }

    @Test
    public void loadAccountsEmitsEmptyWhenListIsEmpty() {
        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repository).listAccounts(any());

        viewModel.loadAccounts();

        UiState<List<Account>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.EMPTY, state.getStatus());
    }

    @Test
    public void loadAccountsEmitsErrorOnFailure() {
        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onError(new ApiError(500, "Server Error", "Server error", "server-error", null));
            return null;
        }).when(repository).listAccounts(any());

        viewModel.loadAccounts();

        UiState<List<Account>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.ERROR, state.getStatus());
        assertEquals("Server error", state.getErrorMessage());
    }

    @Test
    public void createAccountSuccessSetsMessageAndReloads() {
        Account created = new Account("id-2", "Cash", "cash", 5000L, 5000L, 0L);
        doAnswer(invocation -> {
            ResultCallback<Account> cb = invocation.getArgument(3);
            cb.onSuccess(created);
            return null;
        }).when(repository).createAccount(eq("Cash"), eq("cash"), eq(5000L), any());

        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onSuccess(Collections.singletonList(created));
            return null;
        }).when(repository).listAccounts(any());

        viewModel.createAccount("Cash", "cash", 5000L);

        assertEquals("Cash added", viewModel.getMessage().getValue());
        verify(repository, times(1)).listAccounts(any());
    }

    @Test
    public void deleteAccountErrorSurfacesConflictMessage() {
        Account existing = new Account("id-1", "HDFC", "bank", 0L, 100L, 2L);
        doAnswer(invocation -> {
            ResultCallback<Void> cb = invocation.getArgument(1);
            cb.onError(new ApiError(409, "Conflict", "Account has linked transactions", "account-in-use", null));
            return null;
        }).when(repository).deleteAccount(eq("id-1"), any());

        viewModel.deleteAccount(existing);

        assertEquals("Account has linked transactions", viewModel.getMessage().getValue());
        verify(repository, times(0)).listAccounts(any());
    }

    @Test
    public void staleLoadResponseDoesNotOverwriteNewerStateAndCancelsPrevious() {
        List<ResultCallback<List<Account>>> callbacks = new ArrayList<>();
        RequestHandle firstHandle = mock(RequestHandle.class);
        RequestHandle secondHandle = mock(RequestHandle.class);

        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(0));
            return callbacks.size() == 1 ? firstHandle : secondHandle;
        }).when(repository).listAccounts(any());

        viewModel.loadAccounts();
        viewModel.loadAccounts();

        verify(firstHandle, times(1)).cancel();

        Account newer = new Account("id-new", "New Bank", "bank", 0L, 9000L, 1L);
        callbacks.get(1).onSuccess(Collections.singletonList(newer));
        // Deliver stale error from the first request after the second has already succeeded.
        callbacks.get(0).onError(new ApiError(500, "Error", "Old failure", "server-error", null));

        UiState<List<Account>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals("New Bank", state.getData().get(0).getName());
    }

    @Test
    public void onClearedCancelsInFlightRequestAndIgnoresLateResponse() {
        List<ResultCallback<List<Account>>> callbacks = new ArrayList<>();
        RequestHandle handle = mock(RequestHandle.class);

        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(0));
            return handle;
        }).when(repository).listAccounts(any());

        viewModel.loadAccounts();
        viewModel.onCleared();

        verify(handle, times(1)).cancel();
        callbacks.get(0).onSuccess(Collections.singletonList(
                new Account("id-1", "Late", "bank", 0L, 100L, 0L)
        ));
        UiState<List<Account>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.LOADING, state.getStatus());
    }

    @Test
    public void duplicateCreateAccountIsIgnoredWhileMutationInFlight() {
        List<ResultCallback<Account>> callbacks = new ArrayList<>();
        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(3));
            return null;
        }).when(repository).createAccount(any(), any(), eq(1000L), any());

        viewModel.createAccount("Wallet", "wallet", 1000L);
        viewModel.createAccount("Wallet", "wallet", 1000L);

        assertEquals(1, callbacks.size());
        assertEquals(Boolean.TRUE, viewModel.getMutationInProgress().getValue());

        callbacks.get(0).onError(new ApiError(500, "Error", "Failed", "server-error", null));
        assertEquals(Boolean.FALSE, viewModel.getMutationInProgress().getValue());
    }

    @Test
    public void safeSumBalancesComputesTotalAndDetectsOverflow() {
        assertEquals(Long.valueOf(0L), AccountsViewModel.safeSumBalances(Collections.emptyList()));
        assertEquals(
                Long.valueOf(4500L),
                AccountsViewModel.safeSumBalances(Arrays.asList(
                        new Account("1", "Search Bank", "bank", 10000L, 4500L, 4L)
                ))
        );
        assertNull(AccountsViewModel.safeSumBalances(Arrays.asList(
                new Account("1", "A", "bank", 0L, Long.MAX_VALUE, 0L),
                new Account("2", "B", "cash", 0L, 1L, 0L)
        )));
    }
}
