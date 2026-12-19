package com.paisasync.android.ui.settings;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.databinding.DialogCategoryFormBinding;
import com.paisasync.android.databinding.FragmentCategoriesBinding;
import com.paisasync.android.domain.model.Category;
import java.util.ArrayList;
import java.util.List;

/** Manage Categories screen for built-in and custom expense/income categories. */
public class CategoriesFragment extends Fragment {

    private static final String STATE_SELECTED_TYPE = "selected_category_type";

    private FragmentCategoriesBinding binding;
    private CategoriesViewModel viewModel;
    private CategoriesAdapter adapter;
    private List<Category> allCategories = new ArrayList<>();
    private boolean suppressingToggleCallback = false;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentCategoriesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        CategoryRepository repository = ((PaisaSyncApp) requireActivity().getApplication())
                .getCategoryRepository();
        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new CategoriesViewModel(repository);
            }
        }).get(CategoriesViewModel.class);

        if (savedInstanceState != null && viewModel.getState().getValue() == null) {
            String restoredType = savedInstanceState.getString(STATE_SELECTED_TYPE, CategoriesViewModel.TYPE_EXPENSE);
            viewModel.setSelectedType(restoredType);
        }

        adapter = new CategoriesAdapter(new CategoriesAdapter.CategoryActionListener() {
            @Override
            public void onRenameCategory(Category category) {
                showCategoryDialog(category);
            }

            @Override
            public void onToggleArchiveCategory(Category category) {
                if (category.isArchived()) {
                    viewModel.restoreCategory(category);
                } else {
                    viewModel.archiveCategory(category);
                }
            }

            @Override
            public void onDeleteCategory(Category category) {
                confirmDelete(category);
            }
        });

        binding.categoriesRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.categoriesRecycler.setAdapter(adapter);

        syncToggleWithSelectedType(viewModel.getCurrentType());
        binding.categoryTypeToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || suppressingToggleCallback) {
                return;
            }
            if (checkedId == R.id.btnTypeIncome) {
                viewModel.setSelectedType(CategoriesViewModel.TYPE_INCOME);
            } else {
                viewModel.setSelectedType(CategoriesViewModel.TYPE_EXPENSE);
            }
        });

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.loadCategories());
        binding.retryButton.setOnClickListener(v -> viewModel.loadCategories());
        binding.addCategoryFab.setOnClickListener(v -> showCategoryDialog(null));

        viewModel.getSelectedType().observe(getViewLifecycleOwner(), type -> {
            syncToggleWithSelectedType(type);
            UiState<List<Category>> currentState = viewModel.getState().getValue();
            if (currentState != null
                    && (currentState.getStatus() == UiState.Status.SUCCESS
                    || currentState.getStatus() == UiState.Status.EMPTY)) {
                applyTypeFilter(type);
            }
        });

        viewModel.getMutationInProgress().observe(getViewLifecycleOwner(), inFlight -> {
            if (binding != null) {
                binding.addCategoryFab.setEnabled(!Boolean.TRUE.equals(inFlight));
            }
        });
        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);
        viewModel.getMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && binding != null) {
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                viewModel.clearMessage();
            }
        });

        if (viewModel.getState().getValue() == null) {
            viewModel.loadCategories();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (viewModel != null) {
            outState.putString(STATE_SELECTED_TYPE, viewModel.getCurrentType());
        }
    }

    private void syncToggleWithSelectedType(String type) {
        if (binding == null) {
            return;
        }
        int desiredId = CategoriesViewModel.TYPE_INCOME.equals(type)
                ? R.id.btnTypeIncome
                : R.id.btnTypeExpense;
        if (binding.categoryTypeToggle.getCheckedButtonId() != desiredId) {
            suppressingToggleCallback = true;
            binding.categoryTypeToggle.check(desiredId);
            suppressingToggleCallback = false;
        }
    }

    private void renderState(UiState<List<Category>> state) {
        binding.swipeRefresh.setRefreshing(false);
        binding.loadingBar.setVisibility(View.GONE);
        binding.emptyView.setVisibility(View.GONE);
        binding.errorView.setVisibility(View.GONE);

        if (state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.loadingBar.setVisibility(View.VISIBLE);
                break;
            case SUCCESS:
                allCategories = state.getData() != null ? state.getData() : new ArrayList<>();
                applyTypeFilter(viewModel.getCurrentType());
                break;
            case EMPTY:
                allCategories = new ArrayList<>();
                adapter.submitList(new ArrayList<>());
                binding.categoriesRecycler.setVisibility(View.GONE);
                binding.emptyView.setVisibility(View.VISIBLE);
                break;
            case ERROR:
                allCategories = new ArrayList<>();
                adapter.submitList(new ArrayList<>());
                binding.categoriesRecycler.setVisibility(View.GONE);
                binding.errorView.setVisibility(View.VISIBLE);
                binding.errorText.setText(state.getErrorMessage() != null
                        ? state.getErrorMessage()
                        : "Could not load categories");
                break;
        }
    }

    private void applyTypeFilter(String selectedType) {
        List<Category> filtered = new ArrayList<>();
        for (Category category : allCategories) {
            if (selectedType != null && selectedType.equalsIgnoreCase(category.getType())) {
                filtered.add(category);
            }
        }
        adapter.submitList(filtered);
        if (filtered.isEmpty()) {
            binding.categoriesRecycler.setVisibility(View.GONE);
            binding.emptyView.setVisibility(View.VISIBLE);
        } else {
            binding.emptyView.setVisibility(View.GONE);
            binding.categoriesRecycler.setVisibility(View.VISIBLE);
        }
    }

    private void showCategoryDialog(@Nullable Category existing) {
        DialogCategoryFormBinding dialogBinding = DialogCategoryFormBinding.inflate(getLayoutInflater());
        if (existing != null) {
            dialogBinding.inputCategoryName.setText(existing.getName());
        }

        String selectedType = viewModel.getCurrentType();
        String title = existing == null
                ? (CategoriesViewModel.TYPE_INCOME.equals(selectedType) ? "Add Income Category" : "Add Expense Category")
                : "Rename Category";
        String positiveLabel = existing == null ? "Add" : "Save";

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(dialogBinding.getRoot())
                .setNegativeButton("Cancel", null)
                .setPositiveButton(positiveLabel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialogBinding.layoutCategoryName.setError(null);
            String name = dialogBinding.inputCategoryName.getText() != null
                    ? dialogBinding.inputCategoryName.getText().toString().trim()
                    : "";
            if (name.isEmpty()) {
                dialogBinding.layoutCategoryName.setError("Category name is required");
                return;
            }
            if (existing == null) {
                viewModel.createCategory(name, selectedType);
            } else {
                viewModel.renameCategory(existing.getId(), name);
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void confirmDelete(Category category) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete category?")
                .setMessage("Delete \"" + category.getName() + "\"? Used categories cannot be deleted — archive instead.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> viewModel.deleteCategory(category))
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
