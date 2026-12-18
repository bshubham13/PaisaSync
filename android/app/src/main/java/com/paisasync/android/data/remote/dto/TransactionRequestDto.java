package com.paisasync.android.data.remote.dto;

public class TransactionRequestDto {
    public final String classification;
    public final String legacyType;
    public final long amountPaise;
    public final String merchant;
    public final String txDate;
    public final String categoryId;
    public final String accountId;
    public final String fromAccountId;
    public final String toAccountId;
    public final String description;

    public TransactionRequestDto(
            String classification,
            String legacyType,
            long amountPaise,
            String merchant,
            String txDate,
            String categoryId,
            String accountId,
            String fromAccountId,
            String toAccountId,
            String description
    ) {
        this.classification = classification;
        this.legacyType = legacyType;
        this.amountPaise = amountPaise;
        this.merchant = merchant;
        this.txDate = txDate;
        this.categoryId = categoryId;
        this.accountId = accountId;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.description = description;
    }
}
