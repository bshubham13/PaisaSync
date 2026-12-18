package com.paisasync.android.data.mapper;

import com.paisasync.android.data.remote.dto.CategoryResponseDto;
import com.paisasync.android.domain.model.Category;
import java.util.ArrayList;
import java.util.List;

public final class CategoryMapper {

    private CategoryMapper() {
    }

    public static Category fromDto(CategoryResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Category response item is null");
        }
        if (isBlank(dto.id) || isBlank(dto.name) || isBlank(dto.type)) {
            throw new IllegalArgumentException("Category response is missing required fields");
        }
        return new Category(
                dto.id,
                dto.code,
                dto.name,
                dto.type,
                dto.isBuiltIn,
                dto.isArchived,
                dto.iconKey,
                dto.accentClass,
                dto.inUse
        );
    }

    public static List<Category> fromDtoList(List<CategoryResponseDto> dtos) {
        if (dtos == null) {
            return new ArrayList<>();
        }
        List<Category> result = new ArrayList<>(dtos.size());
        for (CategoryResponseDto dto : dtos) {
            result.add(fromDto(dto));
        }
        return result;
    }

    /** Returns non-archived categories matching type for new-entry selectors. */
    public static List<Category> filterSelectable(List<Category> categories, String type) {
        if (categories == null) {
            return new ArrayList<>();
        }
        List<Category> result = new ArrayList<>();
        for (Category cat : categories) {
            if (cat != null && !cat.isArchived() && (type == null || type.equals(cat.getType()))) {
                result.add(cat);
            }
        }
        return result;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
