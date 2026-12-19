package com.paisasync.android.core.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Integer-paise monetary helpers matching PaisaSync backend BIGINT semantics.
 */
public final class MoneyFormat {

    private static final Locale IN_LOCALE = new Locale("en", "IN");
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private MoneyFormat() {
    }

    /** Formats integer paise as Indian Rupee display text (e.g. 125050 -> "₹1,250.50"). */
    public static String formatPaise(long amountPaise) {
        BigDecimal rupees = BigDecimal.valueOf(amountPaise).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        NumberFormat fmt = NumberFormat.getCurrencyInstance(IN_LOCALE);
        fmt.setMinimumFractionDigits(amountPaise % 100 == 0 ? 0 : 2);
        fmt.setMaximumFractionDigits(2);
        return fmt.format(rupees);
    }

    /** Parses a decimal INR string into exact integer paise (throws IllegalArgumentException if invalid). */
    public static long parseInrToPaise(String rawInput) {
        if (rawInput == null) {
            throw new IllegalArgumentException("Amount is required");
        }
        String cleaned = rawInput.trim().replace(",", "").replace("₹", "").trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Amount is required");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(cleaned);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Enter a valid numeric amount", ex);
        }
        if (value.scale() > 2) {
            throw new IllegalArgumentException("Amount supports at most 2 decimal places");
        }
        try {
            return value.multiply(ONE_HUNDRED).longValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Amount exceeds supported paise range", ex);
        }
    }
}
