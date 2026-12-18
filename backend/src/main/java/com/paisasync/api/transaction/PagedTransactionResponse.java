package com.paisasync.api.transaction;

import java.util.List;

/** Paginated transaction list response. */
public record PagedTransactionResponse(
        List<TransactionResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious
) {
}
