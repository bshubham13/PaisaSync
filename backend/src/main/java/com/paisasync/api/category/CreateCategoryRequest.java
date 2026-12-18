package com.paisasync.api.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request payload for creating a custom category. */
public record CreateCategoryRequest(
        @NotBlank(message = "Category name is required")
        @Size(max = 40, message = "Category name must be 40 characters or fewer")
        String name,

        @NotNull(message = "Category type is required")
        CategoryType type,

        String iconKey,

        String accentClass
) {
}
