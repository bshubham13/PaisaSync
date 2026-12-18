package com.paisasync.api.budget;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

/** Request payload for creating or updating a monthly category budget. */
public record BudgetRequest(
        @NotBlank(message = "Month is required")
        @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "Month must be in YYYY-MM format")
        String month,

        @NotNull(message = "Category ID is required")
        UUID categoryId,

        @NotNull(message = "Budget limit is required")
        @Min(value = 1, message = "Budget limit must be greater than zero")
        Long limitPaise
) {
}
