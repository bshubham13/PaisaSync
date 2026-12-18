package com.paisasync.android.data.remote.dto;

public class BudgetRequestDto {
    public final String month;
    public final String categoryId;
    public final long limitPaise;

    public BudgetRequestDto(String month, String categoryId, long limitPaise) {
        this.month = month;
        this.categoryId = categoryId;
        this.limitPaise = limitPaise;
    }
}
