package com.paisasync.api.csv;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic bank narration cleaner preserving full normalized description and extracting a clean merchant. */
@Component
public class NarrationCleaner {

    public static final int MAX_MERCHANT_LENGTH = 120;
    public static final int MAX_DESCRIPTION_LENGTH = 240;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern IFSC_CODE = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    private static final Pattern MASKED_CARD = Pattern.compile("^[0-9]{4}[Xx*]{4,}[0-9]{2,4}$|^[Xx*]{4,}[0-9]{4}$");
    private static final Pattern LONG_DIGITS = Pattern.compile("^\\d{5,}$");
    private static final Pattern ALPHANUM_REF = Pattern.compile("^(?=.*\\d)[A-Z0-9]{10,}$");
    private static final Pattern VPA_SUFFIX = Pattern.compile("@[a-zA-Z0-9._-]+$");

    private static final Set<String> NOISE_TOKENS = Set.of(
            "UPI", "UPIAR", "UPIN", "IMPS", "NEFT", "RTGS", "POS", "NFS", "ECOM",
            "DR", "CR", "P2A", "P2P", "P2M", "IN", "OUT", "TXN", "REF", "NO",
            "DEBIT", "CREDIT", "PURCHASE", "PAYMENT", "PAY", "TRANSFER", "TFR",
            "BANK", "HDFC", "HDFCBANK", "ICICI", "ICICIBANK", "SBI", "SBIN",
            "AXIS", "AXISBANK", "UTIB", "KOTAK", "KKBK", "YESB", "YESBANK",
            "IDFC", "IDFB", "PNB", "PUNB", "BOB", "BARB", "INDUSIND", "INDB",
            "OKAXIS", "OKHDFCBANK", "OKICICI", "OKSBI", "YBL", "IBL", "AXL", "PTSBI"
    );

    public record CleanedNarration(String merchant, String description) {
    }

    public CleanedNarration clean(String rawNarration) {
        String normalizedFull = rawNarration == null
                ? ""
                : WHITESPACE.matcher(rawNarration.trim()).replaceAll(" ");

        String description = truncate(normalizedFull, MAX_DESCRIPTION_LENGTH);
        if (normalizedFull.isEmpty()) {
            return new CleanedNarration("Unknown Merchant", "");
        }

        String upper = normalizedFull.toUpperCase(Locale.ENGLISH);
        if (isAtmNarration(upper)) {
            return new CleanedNarration("ATM Withdrawal", description);
        }

        String extracted = extractMerchantTokens(normalizedFull);
        if (extracted.isEmpty()) {
            extracted = truncate(normalizedFull, MAX_MERCHANT_LENGTH);
        }
        String merchant = truncate(titleCase(extracted), MAX_MERCHANT_LENGTH);
        if (merchant.isEmpty()) {
            merchant = "Unknown Merchant";
        }
        return new CleanedNarration(merchant, description);
    }

    private static boolean isAtmNarration(String upper) {
        return upper.startsWith("ATM ")
                || upper.startsWith("ATM/")
                || upper.startsWith("ATM-")
                || upper.contains("ATM WDL")
                || upper.contains("CASH WDL")
                || upper.startsWith("NFS/CASH");
    }

    private static String extractMerchantTokens(String normalizedFull) {
        String[] rawSegments = normalizedFull.split("[/|\\-]+");

        List<String> kept = new ArrayList<>();
        List<String> vpaHandles = new ArrayList<>();
        for (String seg : rawSegments) {
            String trimmed = seg.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] words = trimmed.split("\\s+");
            for (String w : words) {
                String cleanedWord = w.replaceAll("^[^a-zA-Z0-9&'.@]+|[^a-zA-Z0-9&'.@]+$", "");
                if (cleanedWord.isEmpty()) {
                    continue;
                }
                if (cleanedWord.contains("@")) {
                    String beforeAt = VPA_SUFFIX.matcher(cleanedWord).replaceAll("").trim();
                    if (!beforeAt.isEmpty() && !isNoise(beforeAt)) {
                        vpaHandles.add(beforeAt);
                    }
                    continue;
                }
                if (!isNoise(cleanedWord) && (kept.isEmpty() || !kept.get(kept.size() - 1).equalsIgnoreCase(cleanedWord))) {
                    kept.add(cleanedWord);
                }
            }
        }
        List<String> result = kept.isEmpty() ? vpaHandles : kept;
        return String.join(" ", result).trim();
    }

    private static boolean isNoise(String token) {
        String upper = token.toUpperCase(Locale.ENGLISH);
        if (NOISE_TOKENS.contains(upper)) {
            return true;
        }
        if (IFSC_CODE.matcher(upper).matches()
                || MASKED_CARD.matcher(upper).matches()
                || LONG_DIGITS.matcher(upper).matches()
                || ALPHANUM_REF.matcher(upper).matches()) {
            return true;
        }
        return upper.matches("^\\d+$") && upper.length() >= 3;
    }

    private static String titleCase(String input) {
        String[] words = input.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            if (word.length() == 1) {
                sb.append(word.toUpperCase(Locale.ENGLISH));
            } else {
                sb.append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1).toLowerCase(Locale.ENGLISH));
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s == null ? "" : s;
        }
        return s.substring(0, maxLen).trim();
    }
}
