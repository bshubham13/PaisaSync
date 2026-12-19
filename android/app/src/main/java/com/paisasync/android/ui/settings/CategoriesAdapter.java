package com.paisasync.android.ui.settings;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.paisasync.android.databinding.ItemCategoryBinding;
import com.paisasync.android.domain.model.Category;
import java.util.Objects;

/** RecyclerView ListAdapter displaying built-in and custom categories with archive/delete guards. */
public class CategoriesAdapter extends ListAdapter<Category, CategoriesAdapter.CategoryViewHolder> {

    public interface CategoryActionListener {
        void onRenameCategory(Category category);
        void onToggleArchiveCategory(Category category);
        void onDeleteCategory(Category category);
    }

    private static final DiffUtil.ItemCallback<Category> DIFF_CALLBACK = new DiffUtil.ItemCallback<Category>() {
        @Override
        public boolean areItemsTheSame(@NonNull Category oldItem, @NonNull Category newItem) {
            return Objects.equals(oldItem.getId(), newItem.getId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Category oldItem, @NonNull Category newItem) {
            return Objects.equals(oldItem.getName(), newItem.getName())
                    && Objects.equals(oldItem.getType(), newItem.getType())
                    && oldItem.isBuiltIn() == newItem.isBuiltIn()
                    && oldItem.isArchived() == newItem.isArchived()
                    && oldItem.isInUse() == newItem.isInUse()
                    && Objects.equals(oldItem.getIconKey(), newItem.getIconKey())
                    && Objects.equals(oldItem.getAccentClass(), newItem.getAccentClass());
        }
    };

    private final CategoryActionListener listener;

    public CategoriesAdapter(CategoryActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public CategoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCategoryBinding binding = ItemCategoryBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new CategoryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CategoryViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class CategoryViewHolder extends RecyclerView.ViewHolder {

        private final ItemCategoryBinding binding;

        CategoryViewHolder(ItemCategoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Category category, CategoryActionListener listener) {
            binding.categoryName.setText(category.getName());
            binding.categoryMeta.setText(buildMetaLabel(category));
            binding.categoryName.setAlpha(category.isArchived() ? 0.6f : 1.0f);

            if (category.isBuiltIn()) {
                binding.renameCategoryBtn.setVisibility(View.GONE);
                binding.archiveRestoreBtn.setVisibility(View.GONE);
                binding.deleteCategoryBtn.setVisibility(View.GONE);
                binding.renameCategoryBtn.setOnClickListener(null);
                binding.archiveRestoreBtn.setOnClickListener(null);
                binding.deleteCategoryBtn.setOnClickListener(null);
            } else {
                binding.renameCategoryBtn.setVisibility(View.VISIBLE);
                binding.archiveRestoreBtn.setVisibility(View.VISIBLE);
                binding.deleteCategoryBtn.setVisibility(View.VISIBLE);

                binding.archiveRestoreBtn.setContentDescription(
                        category.isArchived() ? "Restore category" : "Archive category"
                );
                binding.archiveRestoreBtn.setImageResource(
                        category.isArchived()
                                ? android.R.drawable.ic_menu_revert
                                : android.R.drawable.ic_menu_close_clear_cancel
                );

                boolean canDelete = category.canDelete();
                binding.deleteCategoryBtn.setEnabled(canDelete);
                binding.deleteCategoryBtn.setAlpha(canDelete ? 1.0f : 0.35f);

                binding.renameCategoryBtn.setOnClickListener(v -> listener.onRenameCategory(category));
                binding.archiveRestoreBtn.setOnClickListener(v -> listener.onToggleArchiveCategory(category));
                binding.deleteCategoryBtn.setOnClickListener(
                        canDelete ? v -> listener.onDeleteCategory(category) : null
                );
            }
        }

        private static String buildMetaLabel(Category category) {
            if (category.isBuiltIn()) {
                return "Built-in";
            }
            StringBuilder sb = new StringBuilder("Custom");
            if (category.isArchived()) {
                sb.append(" · Archived");
            }
            if (category.isInUse()) {
                sb.append(" · In use");
            }
            return sb.toString();
        }
    }
}
