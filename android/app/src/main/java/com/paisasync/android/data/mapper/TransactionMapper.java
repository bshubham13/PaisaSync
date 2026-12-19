package com.paisasync.android.data.mapper;

import com.paisasync.android.data.remote.dto.PagedTransactionResponseDto;
import com.paisasync.android.data.remote.dto.TransactionRequestDto;
import com.paisasync.android.data.remote.dto.TransactionResponseDto;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import java.util.ArrayList;
import java.util.List;

public final class TransactionMapper {

    private TransactionMapper() {
    }

    public static Transaction fromDto(TransactionResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Transaction response item is null");
        }
        if (isBlank(dto.id) || isBlank(dto.classification) || isBlank(dto.legacyType) || isBlank(dto.txDate)) {
            throw new IllegalArgumentException("Transaction response is missing required fields");
        }
        if (!isKnownClassification(dto.classification)) {
            throw new IllegalArgumentException("Unsupported transaction classification: " + dto.classification);
        }
        if (dto.amountPaise <= 0L) {
            throw new IllegalArgumentException("Transaction amountPaise must be greater than zero");
        }
        String expectedLegacy = Transaction.defaultLegacyTypeFor(dto.classification);
        if (!expectedLegacy.equals(dto.legacyType)) {
            throw new IllegalArgumentException(
                    "Mismatched legacyType '" + dto.legacyType + "' for classification " + dto.classification
            );
        }
        return new Transaction(
                dto.id,
                dto.classification,
                dto.legacyType,
                dto.amountPaise,
                dto.merchant != null ? dto.merchant : "",
                dto.txDate,
                dto.categoryId,
                dto.accountId,
                dto.fromAccountId,
                dto.toAccountId,
                dto.description
        );
    }

    public static TransactionPage fromPageDto(PagedTransactionResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Transaction page response is null");
        }
        List<Transaction> mapped = new ArrayList<>();
        if (dto.items != null) {
            for (TransactionResponseDto item : dto.items) {
                mapped.add(fromDto(item));
            }
        }
        return new TransactionPage(
                mapped,
                dto.page,
                dto.size,
                dto.totalElements,
                dto.totalPages,
                dto.hasNext,
                dto.hasPrevious
        );
    }

    public static TransactionRequestDto toRequestDto(
            String classification,
            long amountPaise,
            String merchant,
            String txDate,
            String categoryId,
            String accountId,
            String fromAccountId,
            String toAccountId,
            String description
    ) {
        String legacyType = Transaction.defaultLegacyTypeFor(classification);
        String trimmedMerchant = emptyToNull(merchant);
        String trimmedDesc = emptyToNull(description);
        if (Transaction.TRANSFER.equals(classification)) {
            return new TransactionRequestDto(
                    classification,
                    legacyType,
                    amountPaise,
                    trimmedMerchant,
                    txDate,
                    null,
                    null,
                    fromAccountId,
                    toAccountId,
                    trimmedDesc
            );
        }
        String resolvedCategoryId = Transaction.LOAN_RECEIVED.equals(classification) ? null : categoryId;
        return new TransactionRequestDto(
                classification,
                legacyType,
                amountPaise,
                trimmedMerchant,
                txDate,
                resolvedCategoryId,
                accountId,
                null,
                null,
                trimmedDesc
        );
    }

    /**
     * Returns categories selectable in the transaction form.
     * Archived categories are excluded for new transactions, while an existing transaction's
     * archived category is preserved so historical records remain editable without losing it.
     */
    public static List<Category> selectableCategoriesForForm(
            List<Category> allCategories,
            String categoryType,
            String existingCategoryId
    ) {
        List<Category> result = new ArrayList<>();
        if (allCategories == null) {
            return result;
        }
        for (Category cat : allCategories) {
            if (cat == null) {
                continue;
            }
            if (!categoryType.equalsIgnoreCase(cat.getType())) {
                continue;
            }
            boolean isPreservedExisting = existingCategoryId != null && existingCategoryId.equals(cat.getId());
            if (!cat.isArchived() || isPreservedExisting) {
                result.add(cat);
            }
        }
        return result;
    }

    private static boolean isKnownClassification(String classification) {
        return Transaction.EXPENSE.equals(classification)
                || Transaction.INCOME.equals(classification)
                || Transaction.TRANSFER.equals(classification)
                || Transaction.LOAN_RECEIVED.equals(classification);
    }

    private static String emptyToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
