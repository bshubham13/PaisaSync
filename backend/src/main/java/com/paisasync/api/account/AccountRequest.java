package com.paisasync.api.account;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request payload for creating or updating an account. */
public record AccountRequest(
        @NotBlank(message = "Account name is required")
        @Size(max = 40, message = "Account name must be 40 characters or fewer")
        String name,

        @NotNull(message = "Account type is required")
        AccountType type,

        @NotNull(message = "Opening balance is required")
        @Min(value = 0, message = "Opening balance cannot be negative")
        Long openingBalancePaise
) {
}
