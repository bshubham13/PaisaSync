package com.paisasync.api.category;

import java.util.UUID;

/** Response payload representing a built-in or custom category. */
public record CategoryResponse(
        UUID id,
        String code,
        String name,
        CategoryType type,
        boolean isBuiltIn,
        boolean isArchived,
        String iconKey,
        String accentClass,
        boolean inUse
) {
}
