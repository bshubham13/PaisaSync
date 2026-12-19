package com.paisasync.android.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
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
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Category;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

public class CategoriesViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private CategoryRepository repository;
    private CategoriesViewModel viewModel;

    @Before
    public void setUp() {
        repository = mock(CategoryRepository.class);
        viewModel = new CategoriesViewModel(repository);
    }

    @Test
    public void loadCategoriesRequestsArchivedIncluded() {
        Category active = new Category("1", "food", "Food", "expense", true, false, "utensils", "", false);
        Category archived = new Category("2", null, "Old", "expense", false, true, "banknote", "", true);
        doAnswer(invocation -> {
            ResultCallback<List<Category>> cb = invocation.getArgument(2);
            cb.onSuccess(Arrays.asList(active, archived));
            return null;
        }).when(repository).listCategories(isNull(), eq(true), any());

        viewModel.loadCategories();

        UiState<List<Category>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(2, state.getData().size());
        verify(repository).listCategories(isNull(), eq(true), any());
    }

    @Test
    public void archiveAndRestoreReloadCategories() {
        Category custom = new Category("c1", null, "Pets", "expense", false, false, "banknote", "", true);
        Category archived = new Category("c1", null, "Pets", "expense", false, true, "banknote", "", true);

        doAnswer(invocation -> {
            ResultCallback<Category> cb = invocation.getArgument(1);
            cb.onSuccess(archived);
            return null;
        }).when(repository).archiveCategory(eq("c1"), any());

        doAnswer(invocation -> {
            ResultCallback<Category> cb = invocation.getArgument(1);
            cb.onSuccess(custom);
            return null;
        }).when(repository).restoreCategory(eq("c1"), any());

        doAnswer(invocation -> {
            ResultCallback<List<Category>> cb = invocation.getArgument(2);
            cb.onSuccess(Arrays.asList(custom));
            return null;
        }).when(repository).listCategories(isNull(), eq(true), any());

        viewModel.archiveCategory(custom);
        assertEquals("Pets archived", viewModel.getMessage().getValue());

        viewModel.restoreCategory(archived);
        assertEquals("Pets restored", viewModel.getMessage().getValue());

        verify(repository, times(2)).listCategories(isNull(), eq(true), any());
    }

    @Test
    public void deleteCategoryErrorSurfacesInUseMessage() {
        Category custom = new Category("c1", null, "Pets", "expense", false, false, "banknote", "", true);
        doAnswer(invocation -> {
            ResultCallback<Void> cb = invocation.getArgument(1);
            cb.onError(new ApiError(409, "Conflict", "Used categories cannot be deleted — archive instead", "category-in-use", null));
            return null;
        }).when(repository).deleteCategory(eq("c1"), any());

        viewModel.deleteCategory(custom);

        assertEquals("Used categories cannot be deleted — archive instead", viewModel.getMessage().getValue());
        verify(repository, times(0)).listCategories(any(), any(Boolean.class), any());
    }

    @Test
    public void selectedTypeDefaultsToExpenseAndRetainsIncome() {
        assertEquals(CategoriesViewModel.TYPE_EXPENSE, viewModel.getCurrentType());
        viewModel.setSelectedType(CategoriesViewModel.TYPE_INCOME);
        assertEquals(CategoriesViewModel.TYPE_INCOME, viewModel.getSelectedType().getValue());
        viewModel.setSelectedType("unknown");
        assertEquals(CategoriesViewModel.TYPE_EXPENSE, viewModel.getCurrentType());
    }

    @Test
    public void staleCategoryLoadIsIgnoredAndPreviousHandleCancelled() {
        List<ResultCallback<List<Category>>> callbacks = new ArrayList<>();
        RequestHandle firstHandle = mock(RequestHandle.class);
        RequestHandle secondHandle = mock(RequestHandle.class);

        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(2));
            return callbacks.size() == 1 ? firstHandle : secondHandle;
        }).when(repository).listCategories(isNull(), eq(true), any());

        viewModel.loadCategories();
        viewModel.loadCategories();

        verify(firstHandle, times(1)).cancel();

        Category newer = new Category("2", null, "Fresh", "income", false, false, "wallet", "", false);
        callbacks.get(1).onSuccess(Collections.singletonList(newer));
        callbacks.get(0).onSuccess(Collections.singletonList(
                new Category("1", null, "Stale", "expense", false, false, "banknote", "", false)
        ));

        UiState<List<Category>> state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals("Fresh", state.getData().get(0).getName());
    }

    @Test
    public void duplicateCreateCategoryIsIgnoredWhileMutationInFlight() {
        List<ResultCallback<Category>> callbacks = new ArrayList<>();
        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(4));
            return null;
        }).when(repository).createCategory(any(), any(), isNull(), isNull(), any());

        viewModel.createCategory("Pets", "expense");
        viewModel.createCategory("Pets", "expense");

        assertEquals(1, callbacks.size());
        assertEquals(Boolean.TRUE, viewModel.getMutationInProgress().getValue());

        callbacks.get(0).onError(new ApiError(409, "Conflict", "Exists", "category-already-exists", null));
        assertEquals(Boolean.FALSE, viewModel.getMutationInProgress().getValue());
    }
}
