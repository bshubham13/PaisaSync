package com.paisasync.android.domain.model;

/** Immutable domain model for a user account with server-derived paise balance. */
public final class Account {
    private final String id;
    private final String name;
    private final String type;
    private final long openingBalancePaise;
    private final long balancePaise;
    private final long transactionCount;

    public Account(
            String id,
            String name,
            String type,
            long openingBalancePaise,
            long balancePaise,
            long transactionCount
    ) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.openingBalancePaise = openingBalancePaise;
        this.balancePaise = balancePaise;
        this.transactionCount = transactionCount;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public long getOpeningBalancePaise() {
        return openingBalancePaise;
    }

    public long getBalancePaise() {
        return balancePaise;
    }

    public long getTransactionCount() {
        return transactionCount;
    }
}
