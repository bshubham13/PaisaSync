package com.paisasync.android.ui.analytics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.SpendingTrend;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class AnalyticsViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AnalyticsRepository repository;
    private AnalyticsViewModel viewModel;

    @Before
    public void setUp() {
        repository = mock(AnalyticsRepository.class);
        viewModel = new AnalyticsViewModel(repository);
    }

    @Test
    public void refreshAllLoadsAllSixEndpoints() {
        stubMonths(Collections.singletonList("2026-12"));
        stubAllForTimeframe("all", 10000L, 4000L, 1L);

        viewModel.refreshAll();

        UiState<AnalyticsViewModel.AnalyticsData> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(10000L, state.getData().getOverview().getIncomePaise());
        assertEquals(1, viewModel.getAvailableMonths().getValue().size());

        verify(repository).getAvailableMonths(any());
        verify(repository).getOverview(eq("all"), any());
        verify(repository).getCategoryExpenses(eq("all"), any());
        verify(repository).getMonthlyComparison(eq("all"), any());
        verify(repository).getSpendingTrend(eq("all"), any());
        verify(repository).getInsights(eq("all"), any());
    }

    @Test
    public void setTimeframeCancelsPreviousHandlesAndLoadsNewTimeframe() {
        RequestHandle ovHandle = mock(RequestHandle.class);
        RequestHandle catHandle = mock(RequestHandle.class);
        RequestHandle monHandle = mock(RequestHandle.class);
        RequestHandle trHandle = mock(RequestHandle.class);
        RequestHandle insHandle = mock(RequestHandle.class);

        doAnswer(invocation -> ovHandle).when(repository).getOverview(eq("all"), any());
        doAnswer(invocation -> catHandle).when(repository).getCategoryExpenses(eq("all"), any());
        doAnswer(invocation -> monHandle).when(repository).getMonthlyComparison(eq("all"), any());
        doAnswer(invocation -> trHandle).when(repository).getSpendingTrend(eq("all"), any());
        doAnswer(invocation -> insHandle).when(repository).getInsights(eq("all"), any());

        stubAllForTimeframe("2026-12", 5000L, 2000L, 2L);

        viewModel.loadAnalytics();
        viewModel.setTimeframe("2026-12");

        verify(ovHandle, times(1)).cancel();
        verify(catHandle, times(1)).cancel();
        verify(monHandle, times(1)).cancel();
        verify(trHandle, times(1)).cancel();
        verify(insHandle, times(1)).cancel();

        UiState<AnalyticsViewModel.AnalyticsData> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(5000L, state.getData().getOverview().getIncomePaise());
    }

    @Test
    public void loadAnalyticsEmitsEmptyWhenNoTransactionsAndEmptySeries() {
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onSuccess(new FinancialOverview(0L, 0L, 0L, null, 0L));
            return null;
        }).when(repository).getOverview(eq("all"), any());
        doAnswer(invocation -> {
            ResultCallback<List<CategoryExpense>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repository).getCategoryExpenses(eq("all"), any());
        doAnswer(invocation -> {
            ResultCallback<List<MonthlyComparison>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repository).getMonthlyComparison(eq("all"), any());
        doAnswer(invocation -> {
            ResultCallback<SpendingTrend> cb = invocation.getArgument(1);
            cb.onSuccess(new SpendingTrend("monthly", Collections.emptyList()));
            return null;
        }).when(repository).getSpendingTrend(eq("all"), any());
        doAnswer(invocation -> {
            ResultCallback<AnalyticsInsights> cb = invocation.getArgument(1);
            cb.onSuccess(new AnalyticsInsights(null, null, 0L, 0, null));
            return null;
        }).when(repository).getInsights(eq("all"), any());

        viewModel.loadAnalytics();

        UiState<AnalyticsViewModel.AnalyticsData> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.EMPTY, state.getStatus());
    }

    private void stubMonths(List<String> months) {
        doAnswer(invocation -> {
            ResultCallback<List<String>> cb = invocation.getArgument(0);
            cb.onSuccess(months);
            return null;
        }).when(repository).getAvailableMonths(any());
    }

    private void stubAllForTimeframe(String tf, long income, long expenses, long count) {
        doAnswer(invocation -> {
            ResultCallback<FinancialOverview> cb = invocation.getArgument(1);
            cb.onSuccess(new FinancialOverview(income, expenses, income - expenses, 60.0, count));
            return null;
        }).when(repository).getOverview(eq(tf), any());
        doAnswer(invocation -> {
            ResultCallback<List<CategoryExpense>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.singletonList(new CategoryExpense("c1", "Food", expenses, 100.0, count)));
            return null;
        }).when(repository).getCategoryExpenses(eq(tf), any());
        doAnswer(invocation -> {
            ResultCallback<List<MonthlyComparison>> cb = invocation.getArgument(1);
            cb.onSuccess(Collections.singletonList(new MonthlyComparison("2026-12", "Dec", income, expenses, income - expenses)));
            return null;
        }).when(repository).getMonthlyComparison(eq(tf), any());
        doAnswer(invocation -> {
            ResultCallback<SpendingTrend> cb = invocation.getArgument(1);
            cb.onSuccess(new SpendingTrend("daily", Collections.singletonList(new SpendingTrend.Point("2026-12-01", "01 Dec", expenses, count))));
            return null;
        }).when(repository).getSpendingTrend(eq(tf), any());
        doAnswer(invocation -> {
            ResultCallback<AnalyticsInsights> cb = invocation.getArgument(1);
            cb.onSuccess(new AnalyticsInsights(null, null, expenses, 1, null));
            return null;
        }).when(repository).getInsights(eq(tf), any());
    }

    @Test
    public void formatMonthOptionFormatsHumanReadableMonth() {
        assertEquals("December 2026", AnalyticsFragment.formatMonthOption("2026-12"));
        assertEquals("January 2027", AnalyticsFragment.formatMonthOption("2027-01"));
    }
}
