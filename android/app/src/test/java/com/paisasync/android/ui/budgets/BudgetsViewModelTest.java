package com.paisasync.android.ui.budgets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.BudgetSummary;
import com.paisasync.android.domain.model.Category;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class BudgetsViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private BudgetRepository budgetRepository;
    private CategoryRepository categoryRepository;
    private BudgetsViewModel viewModel;

    @Before
    public void setUp() {
        budgetRepository = mock(BudgetRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        viewModel = new BudgetsViewModel(budgetRepository, categoryRepository);
    }

    @Test
    public void monthArithmeticAndValidationHandleYearBoundaries() {
        assertEquals("2027-01", BudgetsViewModel.addMonths("2026-12", 1));
        assertEquals("2025-12", BudgetsViewModel.addMonths("2026-01", -1));
        assertTrue(BudgetsViewModel.isValidMonth("2026-01"));
        assertTrue(BudgetsViewModel.isValidMonth("2026-12"));
        assertFalse(BudgetsViewModel.isValidMonth("2026-13"));
        assertFalse(BudgetsViewModel.isValidMonth("2026-00"));
        assertFalse(BudgetsViewModel.isValidMonth("2026-1"));
    }

    @Test
    public void refreshAllLoadsBudgetsAndArchivedCategories() {
        Budget budget = sampleBudget("b1", "2026-12", "c1", Budget.STATUS_WARNING);
        stubBudgets(Collections.singletonList(budget));
        stubCategories(Collections.singletonList(
                new Category("c1", null, "Old", "expense", false, true, "banknote", "", true)
        ));

        viewModel.restoreMonthWithoutReload("2026-12");
        viewModel.refreshAll();

        UiState<BudgetList> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(1, state.getData().getItems().size());
        assertEquals(Budget.STATUS_WARNING, state.getData().getItems().get(0).getStatus());
        verify(categoryRepository).listCategories(isNull(), eq(true), any());
    }

    @Test
    public void monthSwitchCancelsStaleLoadAndIgnoresLateResponse() {
        List<ResultCallback<BudgetList>> callbacks = new ArrayList<>();
        RequestHandle firstHandle = mock(RequestHandle.class);
        RequestHandle secondHandle = mock(RequestHandle.class);

        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(1));
            return callbacks.size() == 1 ? firstHandle : secondHandle;
        }).when(budgetRepository).listBudgets(any(), any());

        viewModel.restoreMonthWithoutReload("2026-11");
        viewModel.loadBudgets();
        viewModel.shiftMonth(1);

        assertEquals("2026-12", viewModel.getCurrentMonth());
        verify(firstHandle, times(1)).cancel();

        Budget newer = sampleBudget("b-dec", "2026-12", "c1", Budget.STATUS_EXCEEDED);
        callbacks.get(1).onSuccess(new BudgetList(Collections.singletonList(newer), sampleSummary()));
        callbacks.get(0).onSuccess(new BudgetList(
                Collections.singletonList(sampleBudget("b-nov", "2026-11", "c1", Budget.STATUS_ON_TRACK)),
                sampleSummary()
        ));

        UiState<BudgetList> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals("b-dec", state.getData().getItems().get(0).getId());
    }

    @Test
    public void createUpdateDeleteEachRefreshBudgetsAndCategories() {
        Budget budget = sampleBudget("b1", "2026-12", "c1", Budget.STATUS_ON_TRACK);
        stubBudgets(Collections.singletonList(budget));
        stubCategories(Collections.emptyList());

        doAnswer(invocation -> {
            ResultCallback<Budget> cb = invocation.getArgument(3);
            cb.onSuccess(budget);
            return null;
        }).when(budgetRepository).createBudget(eq("2026-12"), eq("c1"), eq(100000L), any());

        doAnswer(invocation -> {
            ResultCallback<Budget> cb = invocation.getArgument(4);
            cb.onSuccess(budget);
            return null;
        }).when(budgetRepository).updateBudget(eq("b1"), eq("2026-12"), eq("c1"), eq(120000L), any());

        doAnswer(invocation -> {
            ResultCallback<Void> cb = invocation.getArgument(1);
            cb.onSuccess(null);
            return null;
        }).when(budgetRepository).deleteBudget(eq("b1"), any());

        viewModel.createBudget("2026-12", "c1", 100000L);
        viewModel.updateBudget("b1", "2026-12", "c1", 120000L);
        viewModel.deleteBudget(budget);

        verify(budgetRepository, times(3)).listBudgets(any(), any());
        verify(categoryRepository, times(3)).listCategories(isNull(), eq(true), any());
    }

    @Test
    public void failedMutationSurfacesConflictWithoutReloading() {
        doAnswer(invocation -> {
            ResultCallback<Budget> cb = invocation.getArgument(3);
            cb.onError(new ApiError(409, "Conflict", "Budget already exists for this month and category", "budget-already-exists", null));
            return null;
        }).when(budgetRepository).createBudget(eq("2026-12"), eq("c1"), eq(100000L), any());

        viewModel.createBudget("2026-12", "c1", 100000L);

        assertEquals("Budget already exists for this month and category", viewModel.getMessage().getValue());
        verify(budgetRepository, times(0)).listBudgets(any(), any());
        verify(categoryRepository, times(0)).listCategories(any(), any(Boolean.class), any());
    }

    @Test
    public void onClearedCancelsAllActiveHandles() {
        RequestHandle budgetHandle = mock(RequestHandle.class);
        RequestHandle categoryHandle = mock(RequestHandle.class);

        doAnswer(invocation -> budgetHandle).when(budgetRepository).listBudgets(any(), any());
        doAnswer(invocation -> categoryHandle).when(categoryRepository).listCategories(isNull(), eq(true), any());

        viewModel.refreshAll();
        viewModel.onCleared();

        verify(budgetHandle, times(1)).cancel();
        verify(categoryHandle, times(1)).cancel();
    }

    @Test
    public void duplicateCreateBudgetIsIgnoredWhileMutationInFlight() {
        List<ResultCallback<Budget>> callbacks = new ArrayList<>();
        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(3));
            return null;
        }).when(budgetRepository).createBudget(eq("2026-12"), eq("c1"), eq(100000L), any());

        viewModel.createBudget("2026-12", "c1", 100000L);
        viewModel.createBudget("2026-12", "c1", 100000L);

        assertEquals(1, callbacks.size());
        assertTrue(viewModel.isMutationInProgress());

        callbacks.get(0).onError(new ApiError(409, "Conflict", "Exists", "budget-already-exists", null));
        assertFalse(viewModel.isMutationInProgress());
    }

    private void stubBudgets(List<Budget> items) {
        doAnswer(invocation -> {
            ResultCallback<BudgetList> cb = invocation.getArgument(1);
            cb.onSuccess(new BudgetList(items, sampleSummary()));
            return null;
        }).when(budgetRepository).listBudgets(any(), any());
    }

    private void stubCategories(List<Category> list) {
        doAnswer(invocation -> {
            ResultCallback<List<Category>> cb = invocation.getArgument(2);
            cb.onSuccess(list);
            return null;
        }).when(categoryRepository).listCategories(isNull(), eq(true), any());
    }

    private static Budget sampleBudget(String id, String month, String categoryId, String status) {
        return new Budget(id, month, categoryId, 100000L, 80000L, 20000L, 80.0, status, 3L);
    }

    private static BudgetSummary sampleSummary() {
        return new BudgetSummary(100000L, 80000L, 20000L, 80.0, 1, 0);
    }

    @Test
    public void formatMonthLabelFormatsDecemberAndJanuaryRollover() {
        assertEquals("December 2026", BudgetsFragment.formatMonthLabel("2026-12"));
        assertEquals("January 2027", BudgetsFragment.formatMonthLabel("2027-01"));
    }
}
