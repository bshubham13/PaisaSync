package com.paisasync.android.ui.overview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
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
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.FinancialOverview;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class OverviewViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AccountRepository accountRepository;
    private AnalyticsRepository analyticsRepository;
    private OverviewViewModel viewModel;

    @Before
    public void setUp() {
        accountRepository = mock(AccountRepository.class);
        analyticsRepository = mock(AnalyticsRepository.class);
        viewModel = new OverviewViewModel(accountRepository, analyticsRepository);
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
    public void loadOverviewEmitsSuccessWithOverflowFlagWhenSumOverflows() {
        stubAccounts(Arrays.asList(
                new Account("1", "A", "bank", 0L, Long.MAX_VALUE, 1L),
                new Account("2", "B", "cash", 0L, 10L, 1L)
        ));
        stubOverview(new FinancialOverview(10000L, 5000L, 5000L, 50.0, 2L));
        stubInsights(new AnalyticsInsights(null, null, 2500L, 2, null));

        viewModel.loadOverview();

        UiState<OverviewViewModel.OverviewData> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertTrue(state.getData().isTotalBalanceOverflow());
        assertNull(state.getData().getTotalBalancePaise());
    }

    @Test
    public void loadOverviewEmitsEmptyWhenNoAccountsAndNoTransactions() {
        stubAccounts(Collections.emptyList());
        stubOverview(new FinancialOverview(0L, 0L, 0L, null, 0L));
        stubInsights(new AnalyticsInsights(null, null, 0L, 0, null));

        viewModel.loadOverview();

        UiState<OverviewViewModel.OverviewData> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.EMPTY, state.getStatus());
    }

    @Test
    public void loadOverviewEmitsErrorIfAnyCallFails() {
        stubAccounts(Collections.emptyList());
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onError(new ApiError(500, "Server Error", "Boom", "internal-error", null));
            return null;
        }).when(analyticsRepository).getOverview(eq(AnalyticsRepository.TIMEFRAME_ALL), any());
        stubInsights(new AnalyticsInsights(null, null, 0L, 0, null));

        viewModel.loadOverview();

        UiState<OverviewViewModel.OverviewData> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.ERROR, state.getStatus());
        assertEquals("Boom", state.getErrorMessage());
    }

    @Test
    public void onClearedCancelsAllActiveHandles() {
        RequestHandle accHandle = mock(RequestHandle.class);
        RequestHandle ovHandle = mock(RequestHandle.class);
        RequestHandle insHandle = mock(RequestHandle.class);

        doAnswer(invocation -> accHandle).when(accountRepository).listAccounts(any());
        doAnswer(invocation -> ovHandle).when(analyticsRepository).getOverview(eq(AnalyticsRepository.TIMEFRAME_ALL), any());
        doAnswer(invocation -> insHandle).when(analyticsRepository).getInsights(eq(AnalyticsRepository.TIMEFRAME_ALL), any());

        viewModel.loadOverview();
        viewModel.onCleared();

        verify(accHandle, times(1)).cancel();
        verify(ovHandle, times(1)).cancel();
        verify(insHandle, times(1)).cancel();
    }

    private void stubAccounts(List<Account> list) {
        doAnswer(invocation -> {
            ResultCallback<List<Account>> cb = invocation.getArgument(0);
            cb.onSuccess(list);
            return null;
        }).when(accountRepository).listAccounts(any());
    }

    private void stubOverview(FinancialOverview overview) {
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onSuccess(overview);
            return null;
        }).when(analyticsRepository).getOverview(eq(AnalyticsRepository.TIMEFRAME_ALL), any());
    }

    private void stubInsights(AnalyticsInsights insights) {
        doAnswer(invocation -> {
            ResultCallback<AnalyticsInsights> cb = invocation.getArgument(1);
            cb.onSuccess(insights);
            return null;
        }).when(analyticsRepository).getInsights(eq(AnalyticsRepository.TIMEFRAME_ALL), any());
    }
}
