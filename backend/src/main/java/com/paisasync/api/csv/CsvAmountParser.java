package com.paisasync.api.csv;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;

/** Strict monetary parser converting bank statement amounts to integer paise without floating point. */
public final class CsvAmountParser {

    private static final Pattern CURRENCY_PREFIX = Pattern.compile("(?i)^(inr|rs\\.?|₹)\\s*");

    private CsvAmountParser() {
    }

    /** Parses a signed or parenthesized currency amount into signed integer paise (scale <= 2). */
    public static long parseSignedPaise(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Amount is missing");
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            throw new IllegalArgumentException("Amount is empty");
        }

        boolean negative = false;
        if (s.startsWith("(") && s.endsWith(")")) {
            negative = true;
            s = s.substring(1, s.length() - 1).trim();
        }
        if (s.startsWith("-")) {
            negative = !negative;
            s = s.substring(1).trim();
        } else if (s.startsWith("+")) {
            s = s.substring(1).trim();
        }

        s = CURRENCY_PREFIX.matcher(s).replaceFirst("").trim();
        if (s.startsWith("-")) {
            negative = !negative;
            s = s.substring(1).trim();
        } else if (s.startsWith("+")) {
            s = s.substring(1).trim();
        }

        s = s.replace(",", "").replace(" ", "");
        if (s.isEmpty() || !s.matches("^[0-9]+(\\.[0-9]+)?$")) {
            throw new IllegalArgumentException("Invalid amount format: " + raw);
        }

        BigDecimal bd;
        try {
            bd = new BigDecimal(s);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid amount: " + raw, ex);
        }

        if (bd.scale() > 2) {
            throw new IllegalArgumentException("Amount has more than 2 decimal places: " + raw);
        }

        long paise;
        try {
            paise = bd.movePointRight(2).longValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Amount overflows integer paise: " + raw, ex);
        }

        if (negative) {
            try {
                paise = Math.negateExact(paise);
            } catch (ArithmeticException ex) {
                throw new IllegalArgumentException("Amount overflows integer paise: " + raw, ex);
            }
        }
        return paise;
    }

    /** Parses a strictly positive amount (> 0 paise). */
    public static long parsePositivePaise(String raw) {
        long paise = parseSignedPaise(raw);
        if (paise <= 0L) {
            throw new IllegalArgumentException("Amount must be positive: " + raw);
        }
        return paise;
    }

    /** Parses Dr/Cr indicator strings ("DR", "CR", "Debit", "Credit"). Returns true for debit, false for credit. */
    public static boolean parseDrCrIsDebit(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Debit/Credit indicator is missing");
        }
        String norm = raw.trim().toUpperCase(Locale.ENGLISH);
        return switch (norm) {
            case "DR", "D", "DEBIT", "WITHDRAWAL" -> true;
            case "CR", "C", "CREDIT", "DEPOSIT" -> false;
            default -> throw new IllegalArgumentException("Invalid Debit/Credit indicator: " + raw);
        };
    }
}
