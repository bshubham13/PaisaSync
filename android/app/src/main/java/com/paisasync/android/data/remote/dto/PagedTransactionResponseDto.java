package com.paisasync.android.data.remote.dto;

import java.util.List;

public class PagedTransactionResponseDto {
    public List<TransactionResponseDto> items;
    public int page;
    public int size;
    public long totalElements;
    public int totalPages;
    public boolean hasNext;
    public boolean hasPrevious;
}
