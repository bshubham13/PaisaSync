package com.paisasync.api.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload for renaming a custom category. */
public record RenameCategoryRequest(
        @NotBlank(message = "Category name is required")
        @Size(max = 40, message = "Category name must be 40 characters or fewer")
        String name
) {
}
