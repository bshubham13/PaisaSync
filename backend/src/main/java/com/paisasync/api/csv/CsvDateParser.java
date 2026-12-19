package com.paisasync.api.csv;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;

/** Strict date parser supporting common Indian bank CSV date formats. */
public final class CsvDateParser {

    public static final List<String> SUPPORTED_PATTERNS = List.of(
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "dd-MMM-yyyy",
            "yyyy-MM-dd",
            "dd/MM/yy"
    );

    private static final List<DateTimeFormatter> FORMATTERS = List.of(
            strictFormatter("dd/MM/uuuu"),
            strictFormatter("dd-MM-uuuu"),
            strictFormatter("dd-MMM-uuuu"),
            strictFormatter("uuuu-MM-dd"),
            strictFormatter("dd/MM/uu")
    );

    private CsvDateParser() {
    }

    public static LocalDate parse(String raw, String preferredPattern) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Transaction date is missing");
        }
        String trimmed = raw.trim();

        if (preferredPattern != null && !preferredPattern.isBlank()) {
            DateTimeFormatter fmt = formatterForPattern(preferredPattern.trim());
            try {
                return LocalDate.parse(trimmed, fmt);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Invalid date '" + trimmed + "' for format " + preferredPattern, ex);
            }
        }

        for (DateTimeFormatter formatter : FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, formatter);
            } catch (DateTimeParseException ignored) {
                // Try next supported format.
            }
        }
        throw new IllegalArgumentException("Unsupported or invalid date: " + trimmed);
    }

    static DateTimeFormatter formatterForPattern(String pattern) {
        return switch (pattern) {
            case "dd/MM/yyyy", "dd/MM/uuuu" -> FORMATTERS.get(0);
            case "dd-MM-yyyy", "dd-MM-uuuu" -> FORMATTERS.get(1);
            case "dd-MMM-yyyy", "dd-MMM-uuuu" -> FORMATTERS.get(2);
            case "yyyy-MM-dd", "uuuu-MM-dd" -> FORMATTERS.get(3);
            case "dd/MM/yy", "dd/MM/uu" -> FORMATTERS.get(4);
            default -> throw new IllegalArgumentException("Unsupported date format: " + pattern);
        };
    }

    private static DateTimeFormatter strictFormatter(String pattern) {
        return new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern(pattern)
                .toFormatter(Locale.ENGLISH)
                .withResolverStyle(ResolverStyle.STRICT);
    }
}
