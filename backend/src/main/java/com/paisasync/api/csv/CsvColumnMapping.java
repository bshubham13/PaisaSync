package com.paisasync.api.csv;

/** Column mapping configuration for parsing a bank statement CSV. */
public record CsvColumnMapping(
        Character delimiter,
        String dateColumn,
        String dateFormat,
        String narrationColumn,
        AmountMode amountMode,
        String debitColumn,
        String creditColumn,
        String amountColumn,
        String drCrColumn
) {
    public enum AmountMode {
        SPLIT_DEBIT_CREDIT,
        SIGNED_AMOUNT,
        AMOUNT_AND_DR_CR
    }

    public static CsvColumnMapping genericSplit(
            String dateColumn,
            String narrationColumn,
            String debitColumn,
            String creditColumn
    ) {
        return new CsvColumnMapping(
                null,
                dateColumn,
                null,
                narrationColumn,
                AmountMode.SPLIT_DEBIT_CREDIT,
                debitColumn,
                creditColumn,
                null,
                null
        );
    }

    public static CsvColumnMapping genericSigned(
            String dateColumn,
            String narrationColumn,
            String amountColumn
    ) {
        return new CsvColumnMapping(
                null,
                dateColumn,
                null,
                narrationColumn,
                AmountMode.SIGNED_AMOUNT,
                null,
                null,
                amountColumn,
                null
        );
    }

    public static CsvColumnMapping genericAmountAndDrCr(
            String dateColumn,
            String narrationColumn,
            String amountColumn,
            String drCrColumn
    ) {
        return new CsvColumnMapping(
                null,
                dateColumn,
                null,
                narrationColumn,
                AmountMode.AMOUNT_AND_DR_CR,
                null,
                null,
                amountColumn,
                drCrColumn
        );
    }
}
