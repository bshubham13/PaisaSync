package com.paisasync.android.data.mapper;

import static org.junit.Assert.assertEquals;

import com.paisasync.android.data.remote.dto.BudgetListResponseDto;
import com.paisasync.android.data.remote.dto.BudgetProgressResponseDto;
import com.paisasync.android.data.remote.dto.BudgetSummaryResponseDto;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import java.util.Arrays;
import org.junit.Test;

public class BudgetMapperTest {

    @Test
    public void mapsBudgetListPreservingServerDerivedValues() {
        BudgetProgressResponseDto onTrack = itemDto("b1", "2026-12", "c1", 100000L, 50000L, 50000L, 50.0, "on_track", 2L);
        BudgetProgressResponseDto warning = itemDto("b2", "2026-12", "c2", 100000L, 85000L, 15000L, 85.0, "warning", 4L);
        BudgetProgressResponseDto exceeded = itemDto("b3", "2026-12", "c3", 100000L, 125000L, -25000L, 125.0, "exceeded", 6L);

        BudgetSummaryResponseDto summary = new BudgetSummaryResponseDto();
        summary.totalLimitPaise = 300000L;
        summary.totalSpentPaise = 260000L;
        summary.totalRemainingPaise = 40000L;
        summary.percentUsed = 86.7;
        summary.warningCount = 1;
        summary.exceededCount = 1;

        BudgetListResponseDto listDto = new BudgetListResponseDto();
        listDto.items = Arrays.asList(onTrack, warning, exceeded);
        listDto.summary = summary;

        BudgetList result = BudgetMapper.fromListDto(listDto);

        assertEquals(3, result.getItems().size());
        assertEquals(Budget.STATUS_ON_TRACK, result.getItems().get(0).getStatus());
        assertEquals(Budget.STATUS_WARNING, result.getItems().get(1).getStatus());
        assertEquals(Budget.STATUS_EXCEEDED, result.getItems().get(2).getStatus());
        assertEquals(-25000L, result.getItems().get(2).getRemainingPaise());
        assertEquals(6L, result.getItems().get(2).getTransactionCount());

        assertEquals(300000L, result.getSummary().getTotalLimitPaise());
        assertEquals(260000L, result.getSummary().getTotalSpentPaise());
        assertEquals(1, result.getSummary().getWarningCount());
        assertEquals(1, result.getSummary().getExceededCount());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullBudgetDto() {
        BudgetMapper.fromDto(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidStatus() {
        BudgetMapper.fromDto(itemDto("b1", "2026-12", "c1", 1000L, 500L, 500L, 50.0, "unknown_status", 1L));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveLimit() {
        BudgetMapper.fromDto(itemDto("b1", "2026-12", "c1", 0L, 0L, 0L, 0.0, "on_track", 0L));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNaNPercentUsed() {
        BudgetMapper.fromDto(itemDto("b1", "2026-12", "c1", 1000L, 0L, 1000L, Double.NaN, "on_track", 0L));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingSummary() {
        BudgetListResponseDto listDto = new BudgetListResponseDto();
        listDto.items = Arrays.asList();
        listDto.summary = null;
        BudgetMapper.fromListDto(listDto);
    }

    private static BudgetProgressResponseDto itemDto(
            String id,
            String month,
            String categoryId,
            long limitPaise,
            long spentPaise,
            long remainingPaise,
            double percentUsed,
            String status,
            long transactionCount
    ) {
        BudgetProgressResponseDto dto = new BudgetProgressResponseDto();
        dto.id = id;
        dto.month = month;
        dto.categoryId = categoryId;
        dto.limitPaise = limitPaise;
        dto.spentPaise = spentPaise;
        dto.remainingPaise = remainingPaise;
        dto.percentUsed = percentUsed;
        dto.status = status;
        dto.transactionCount = transactionCount;
        return dto;
    }
}
