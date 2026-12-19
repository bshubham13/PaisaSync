package com.paisasync.android.data.mapper;

import com.paisasync.android.data.remote.dto.BudgetListResponseDto;
import com.paisasync.android.data.remote.dto.BudgetProgressResponseDto;
import com.paisasync.android.data.remote.dto.BudgetSummaryResponseDto;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.BudgetSummary;
import java.util.ArrayList;
import java.util.List;

public final class BudgetMapper {

    private BudgetMapper() {
    }

    public static Budget fromDto(BudgetProgressResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Budget response item is null");
        }
        if (isBlank(dto.id) || isBlank(dto.month) || isBlank(dto.categoryId) || isBlank(dto.status)) {
            throw new IllegalArgumentException("Budget response is missing required fields");
        }
        if (dto.limitPaise <= 0L) {
            throw new IllegalArgumentException("Budget limitPaise must be greater than zero");
        }
        if (!isKnownStatus(dto.status)) {
            throw new IllegalArgumentException("Unsupported budget status: " + dto.status);
        }
        if (Double.isNaN(dto.percentUsed) || Double.isInfinite(dto.percentUsed)) {
            throw new IllegalArgumentException("Budget percentUsed must be finite");
        }
        return new Budget(
                dto.id,
                dto.month,
                dto.categoryId,
                dto.limitPaise,
                dto.spentPaise,
                dto.remainingPaise,
                dto.percentUsed,
                dto.status,
                dto.transactionCount
        );
    }

    public static BudgetSummary fromSummaryDto(BudgetSummaryResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Budget summary response is null");
        }
        if (Double.isNaN(dto.percentUsed) || Double.isInfinite(dto.percentUsed)) {
            throw new IllegalArgumentException("Budget summary percentUsed must be finite");
        }
        return new BudgetSummary(
                dto.totalLimitPaise,
                dto.totalSpentPaise,
                dto.totalRemainingPaise,
                dto.percentUsed,
                dto.warningCount,
                dto.exceededCount
        );
    }

    public static BudgetList fromListDto(BudgetListResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Budget list response is null");
        }
        List<Budget> items = new ArrayList<>();
        if (dto.items != null) {
            for (BudgetProgressResponseDto item : dto.items) {
                items.add(fromDto(item));
            }
        }
        BudgetSummary summary = fromSummaryDto(dto.summary);
        return new BudgetList(items, summary);
    }

    private static boolean isKnownStatus(String status) {
        return Budget.STATUS_ON_TRACK.equals(status)
                || Budget.STATUS_WARNING.equals(status)
                || Budget.STATUS_EXCEEDED.equals(status);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
