package com.paisasync.api.csv;

import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.csv.CsvColumnMapping.AmountMode;
import com.paisasync.api.csv.ParsedCsvStatement.Direction;
import com.paisasync.api.csv.ParsedCsvStatement.ParsedCsvRow;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * RFC-4180 compliant bank statement CSV parser with BOM/encoding validation,
 * delimiter detection, header discovery, summary-row filtering, and strict date/paise parsing.
 */
@Component
public class CsvStatementParser {

    public static final int DEFAULT_MAX_FILE_BYTES = 10 * 1024 * 1024;
    public static final int DEFAULT_MAX_ROWS = 5_000;
    private static final int MAX_PREAMBLE_SCAN_ROWS = 50;
    private static final char[] CANDIDATE_DELIMITERS = {',', ';', '\t'};

    private static final Pattern SEPARATOR_PATTERN = Pattern.compile("^[-=*_\\s]{3,}$");
    private static final Pattern PAGE_FOOTER_PATTERN = Pattern.compile("(?i)^page\\s+\\d+\\s+of\\s+\\d+.*$");
    private static final List<String> SUMMARY_EXACT_OR_PREFIX = List.of(
            "opening balance",
            "closing balance",
            "brought forward",
            "carried forward",
            "b/f",
            "c/f",
            "total",
            "grand total",
            "statement summary",
            "end of statement",
            "generated on"
    );

    public ParsedCsvStatement parse(byte[] rawBytes, CsvColumnMapping mapping) {
        return parse(rawBytes, mapping, DEFAULT_MAX_FILE_BYTES, DEFAULT_MAX_ROWS);
    }

    public ParsedCsvStatement parse(
            byte[] rawBytes,
            CsvColumnMapping mapping,
            int maxFileBytes,
            int maxRows
    ) {
        if (mapping == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "missing-column-mapping", "Column mapping is required");
        }
        validateMappingColumns(mapping);

        if (rawBytes == null || rawBytes.length == 0) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "empty-csv-file", "CSV file must not be empty");
        }
        if (rawBytes.length > maxFileBytes) {
            throw new DomainException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "csv-file-too-large",
                    "CSV file exceeds maximum allowed size"
            );
        }

        String fileSha256 = sha256Hex(rawBytes);
        String text = decodeAndValidateEncoding(rawBytes);

        char delimiter = mapping.delimiter() != null
                ? validateDelimiter(mapping.delimiter())
                : detectDelimiter(text);

        List<List<String>> records = parseRfc4180(text, delimiter, maxRows);
        if (records.isEmpty()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "empty-csv-file", "CSV file contains no records");
        }

        HeaderDiscovery header = discoverHeader(records, mapping);
        int ignoredSummaryRows = header.preambleNonBlankCount();

        List<ParsedCsvRow> parsedRows = new ArrayList<>();
        for (int i = header.headerIndex() + 1; i < records.size(); i++) {
            List<String> record = records.get(i);
            int oneBasedRowNumber = i + 1;

            if (isBlankRecord(record)) {
                ignoredSummaryRows++;
                continue;
            }
            if (isRepeatedHeader(record, header.normalizedHeaderTokens())) {
                ignoredSummaryRows++;
                continue;
            }
            if (isSummaryOrFooterRow(record, header)) {
                ignoredSummaryRows++;
                continue;
            }

            parsedRows.add(extractRow(oneBasedRowNumber, record, header, mapping));
        }

        return new ParsedCsvStatement(
                fileSha256,
                delimiter,
                header.headerIndex() + 1,
                records.size(),
                ignoredSummaryRows,
                List.copyOf(parsedRows)
        );
    }

    private static void validateMappingColumns(CsvColumnMapping mapping) {
        if (isBlank(mapping.dateColumn()) || isBlank(mapping.narrationColumn())) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-column-mapping",
                    "Date and narration column names are required");
        }
        if (mapping.amountMode() == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-column-mapping", "Amount mode is required");
        }
        switch (mapping.amountMode()) {
            case SPLIT_DEBIT_CREDIT -> {
                if (isBlank(mapping.debitColumn()) || isBlank(mapping.creditColumn())) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-column-mapping",
                            "Debit and credit column names are required");
                }
            }
            case SIGNED_AMOUNT -> {
                if (isBlank(mapping.amountColumn())) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-column-mapping",
                            "Amount column name is required");
                }
            }
            case AMOUNT_AND_DR_CR -> {
                if (isBlank(mapping.amountColumn()) || isBlank(mapping.drCrColumn())) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-column-mapping",
                            "Amount and Dr/Cr column names are required");
                }
            }
        }
    }

    private static char validateDelimiter(char d) {
        if (d == ',' || d == ';' || d == '\t') {
            return d;
        }
        throw new DomainException(HttpStatus.BAD_REQUEST, "unsupported-delimiter",
                "Only comma, semicolon, and tab delimiters are supported");
    }

    private static String decodeAndValidateEncoding(byte[] rawBytes) {
        if (rawBytes.length >= 2) {
            int b0 = rawBytes[0] & 0xFF;
            int b1 = rawBytes[1] & 0xFF;
            if ((b0 == 0xFE && b1 == 0xFF) || (b0 == 0xFF && b1 == 0xFE)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-csv-encoding",
                        "UTF-16 encoded files are not supported; export as UTF-8 CSV");
            }
        }

        for (byte b : rawBytes) {
            if (b == 0x00) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-csv-encoding",
                        "CSV file contains invalid binary null bytes");
            }
        }

        int offset = 0;
        if (rawBytes.length >= 3
                && (rawBytes[0] & 0xFF) == 0xEF
                && (rawBytes[1] & 0xFF) == 0xBB
                && (rawBytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }

        try {
            String decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(rawBytes, offset, rawBytes.length - offset))
                    .toString();
            if (decoded.startsWith("\uFEFF")) {
                decoded = decoded.substring(1);
            }
            return decoded;
        } catch (CharacterCodingException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-csv-encoding",
                    "CSV file is not valid UTF-8 text");
        }
    }

    static char detectDelimiter(String text) {
        char bestDelimiter = ',';
        int bestScore = -1;

        for (char candidate : CANDIDATE_DELIMITERS) {
            int score = scoreDelimiter(text, candidate);
            if (score > bestScore) {
                bestScore = score;
                bestDelimiter = candidate;
            }
        }
        return bestDelimiter;
    }

    private static int scoreDelimiter(String text, char delimiter) {
        List<Integer> counts = new ArrayList<>();
        boolean inQuotes = false;
        int currentCount = 1;
        boolean lineHasContent = false;
        int len = text.length();

        for (int i = 0; i < len && counts.size() < MAX_PREAMBLE_SCAN_ROWS; i++) {
            char ch = text.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < len && text.charAt(i + 1) == '"') {
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
                lineHasContent = true;
            } else if (!inQuotes && ch == delimiter) {
                currentCount++;
                lineHasContent = true;
            } else if (!inQuotes && (ch == '\n' || ch == '\r')) {
                if (ch == '\r' && i + 1 < len && text.charAt(i + 1) == '\n') {
                    i++;
                }
                if (lineHasContent) {
                    counts.add(currentCount);
                }
                currentCount = 1;
                lineHasContent = false;
            } else if (!Character.isWhitespace(ch)) {
                lineHasContent = true;
            }
        }
        if (lineHasContent && counts.size() < MAX_PREAMBLE_SCAN_ROWS) {
            counts.add(currentCount);
        }

        Map<Integer, Integer> freqByCols = new HashMap<>();
        int maxCols = 1;
        for (int c : counts) {
            if (c >= 2) {
                freqByCols.merge(c, 1, Integer::sum);
                if (c > maxCols) {
                    maxCols = c;
                }
            }
        }
        if (freqByCols.isEmpty()) {
            return 0;
        }
        int bestFreq = 0;
        int bestCols = 0;
        for (Map.Entry<Integer, Integer> entry : freqByCols.entrySet()) {
            int cols = entry.getKey();
            int freq = entry.getValue();
            if (freq > bestFreq || (freq == bestFreq && cols > bestCols)) {
                bestFreq = freq;
                bestCols = cols;
            }
        }
        return bestFreq * 100 + bestCols;
    }

    static List<List<String>> parseRfc4180(String text, char delimiter, int maxRows) {
        List<List<String>> records = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();

        boolean inQuotes = false;
        boolean atFieldStart = true;
        boolean justClosedQuote = false;
        int len = text.length();

        for (int i = 0; i < len; i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        justClosedQuote = true;
                    }
                } else {
                    field.append(ch);
                }
            } else {
                if (justClosedQuote) {
                    if (ch == delimiter) {
                        currentRow.add(field.toString());
                        field.setLength(0);
                        atFieldStart = true;
                        justClosedQuote = false;
                        continue;
                    } else if (ch == '\r' || ch == '\n') {
                        if (ch == '\r' && i + 1 < len && text.charAt(i + 1) == '\n') {
                            i++;
                        }
                        currentRow.add(field.toString());
                        addRecordCheckingLimit(records, currentRow, maxRows);
                        currentRow = new ArrayList<>();
                        field.setLength(0);
                        atFieldStart = true;
                        justClosedQuote = false;
                        continue;
                    } else if (ch == ' ' || ch == '\t') {
                        continue;
                    } else {
                        throw new DomainException(HttpStatus.BAD_REQUEST, "malformed-csv",
                                "Unexpected character after closing quote at record " + (records.size() + 1));
                    }
                }

                if (atFieldStart && ch == '"') {
                    inQuotes = true;
                    atFieldStart = false;
                } else if (ch == delimiter) {
                    currentRow.add(field.toString());
                    field.setLength(0);
                    atFieldStart = true;
                } else if (ch == '\r' || ch == '\n') {
                    if (ch == '\r' && i + 1 < len && text.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(field.toString());
                    addRecordCheckingLimit(records, currentRow, maxRows);
                    currentRow = new ArrayList<>();
                    field.setLength(0);
                    atFieldStart = true;
                } else {
                    if (atFieldStart && ch == ' ') {
                        field.append(ch);
                    } else {
                        atFieldStart = false;
                        field.append(ch);
                    }
                }
            }
        }

        if (inQuotes) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "malformed-csv",
                    "Unclosed quoted field at end of CSV file");
        }

        if (!atFieldStart || !currentRow.isEmpty() || field.length() > 0) {
            currentRow.add(field.toString());
            addRecordCheckingLimit(records, currentRow, maxRows);
        }

        return records;
    }

    private static void addRecordCheckingLimit(
            List<List<String>> records,
            List<String> row,
            int maxRows
    ) {
        if (records.size() >= maxRows) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "csv-row-limit-exceeded",
                    "CSV exceeds maximum allowed limit of " + maxRows + " rows");
        }
        records.add(row);
    }

    private static HeaderDiscovery discoverHeader(List<List<String>> records, CsvColumnMapping mapping) {
        int limit = Math.min(records.size(), MAX_PREAMBLE_SCAN_ROWS);
        int preambleNonBlankCount = 0;

        for (int i = 0; i < limit; i++) {
            List<String> row = records.get(i);
            if (isBlankRecord(row)) {
                continue;
            }
            HeaderDiscovery match = tryMatchHeader(i, row, mapping, preambleNonBlankCount);
            if (match != null) {
                return match;
            }
            preambleNonBlankCount++;
        }

        throw new DomainException(HttpStatus.BAD_REQUEST, "csv-header-not-found",
                "Could not find required CSV header columns within the first " + limit + " rows");
    }

    private static HeaderDiscovery tryMatchHeader(
            int headerIndex,
            List<String> row,
            CsvColumnMapping mapping,
            int preambleNonBlankCount
    ) {
        Map<String, Integer> colIndex = new HashMap<>();
        List<String> normalizedTokens = new ArrayList<>(row.size());
        for (int c = 0; c < row.size(); c++) {
            String norm = normalizeHeader(row.get(c));
            normalizedTokens.add(norm);
            if (!norm.isEmpty()) {
                colIndex.putIfAbsent(norm, c);
            }
        }

        Integer dateIdx = colIndex.get(normalizeHeader(mapping.dateColumn()));
        Integer narrationIdx = colIndex.get(normalizeHeader(mapping.narrationColumn()));
        if (dateIdx == null || narrationIdx == null) {
            return null;
        }

        Integer debitIdx = null;
        Integer creditIdx = null;
        Integer amountIdx = null;
        Integer drCrIdx = null;

        switch (mapping.amountMode()) {
            case SPLIT_DEBIT_CREDIT -> {
                debitIdx = colIndex.get(normalizeHeader(mapping.debitColumn()));
                creditIdx = colIndex.get(normalizeHeader(mapping.creditColumn()));
                if (debitIdx == null || creditIdx == null) {
                    return null;
                }
            }
            case SIGNED_AMOUNT -> {
                amountIdx = colIndex.get(normalizeHeader(mapping.amountColumn()));
                if (amountIdx == null) {
                    return null;
                }
            }
            case AMOUNT_AND_DR_CR -> {
                amountIdx = colIndex.get(normalizeHeader(mapping.amountColumn()));
                drCrIdx = colIndex.get(normalizeHeader(mapping.drCrColumn()));
                if (amountIdx == null || drCrIdx == null) {
                    return null;
                }
            }
        }

        return new HeaderDiscovery(
                headerIndex,
                preambleNonBlankCount,
                List.copyOf(normalizedTokens),
                dateIdx,
                narrationIdx,
                debitIdx,
                creditIdx,
                amountIdx,
                drCrIdx
        );
    }

    private static boolean isRepeatedHeader(List<String> record, List<String> headerTokens) {
        if (record.size() < headerTokens.size()) {
            return false;
        }
        int matches = 0;
        int nonEmptyHeaders = 0;
        for (int i = 0; i < headerTokens.size(); i++) {
            String h = headerTokens.get(i);
            if (!h.isEmpty()) {
                nonEmptyHeaders++;
                if (h.equals(normalizeHeader(record.get(i)))) {
                    matches++;
                }
            }
        }
        return nonEmptyHeaders >= 3 && matches == nonEmptyHeaders;
    }

    private static boolean isSummaryOrFooterRow(List<String> record, HeaderDiscovery header) {
        String firstNonEmpty = "";
        for (String cell : record) {
            if (cell != null && !cell.trim().isEmpty()) {
                firstNonEmpty = cell.trim();
                break;
            }
        }
        if (firstNonEmpty.isEmpty() || SEPARATOR_PATTERN.matcher(firstNonEmpty).matches()
                || PAGE_FOOTER_PATTERN.matcher(firstNonEmpty).matches()) {
            return true;
        }

        String dateCell = getCell(record, header.dateIdx()).trim();
        String narrationCell = getCell(record, header.narrationIdx()).trim();

        String checkTarget = !narrationCell.isEmpty() ? narrationCell : firstNonEmpty;
        String lowerFirst = firstNonEmpty.toLowerCase(Locale.ENGLISH);
        String lowerNarration = checkTarget.toLowerCase(Locale.ENGLISH);

        for (String kw : SUMMARY_EXACT_OR_PREFIX) {
            if (lowerFirst.equals(kw) || lowerFirst.startsWith(kw + " ") || lowerFirst.startsWith(kw + ":")
                    || lowerNarration.equals(kw) || lowerNarration.startsWith(kw + " ")
                    || lowerNarration.startsWith(kw + ":")) {
                return true;
            }
        }

        if (dateCell.isEmpty() && narrationCell.isEmpty()) {
            return true;
        }
        return false;
    }

    private static ParsedCsvRow extractRow(
            int rowNumber,
            List<String> record,
            HeaderDiscovery header,
            CsvColumnMapping mapping
    ) {
        List<String> errors = new ArrayList<>();
        String rawDate = getCell(record, header.dateIdx());
        String rawNarration = getCell(record, header.narrationIdx());

        LocalDate txDate = null;
        try {
            txDate = CsvDateParser.parse(rawDate, mapping.dateFormat());
        } catch (IllegalArgumentException ex) {
            errors.add(ex.getMessage());
        }

        if (rawNarration.trim().isEmpty()) {
            errors.add("Narration is empty");
        }

        Direction direction = null;
        long amountPaise = 0L;

        try {
            switch (mapping.amountMode()) {
                case SPLIT_DEBIT_CREDIT -> {
                    String rawDebit = getCell(record, header.debitIdx()).trim();
                    String rawCredit = getCell(record, header.creditIdx()).trim();
                    long debit = rawDebit.isEmpty() ? 0L : CsvAmountParser.parseSignedPaise(rawDebit);
                    long credit = rawCredit.isEmpty() ? 0L : CsvAmountParser.parseSignedPaise(rawCredit);
                    if (debit < 0L || credit < 0L) {
                        errors.add("Split debit/credit columns must not contain negative values");
                    } else if (debit > 0L && credit > 0L) {
                        errors.add("Row cannot have both debit and credit amounts");
                    } else if (debit == 0L && credit == 0L) {
                        errors.add("Row has zero/empty debit and credit amount");
                    } else if (debit > 0L) {
                        direction = Direction.DEBIT;
                        amountPaise = debit;
                    } else {
                        direction = Direction.CREDIT;
                        amountPaise = credit;
                    }
                }
                case SIGNED_AMOUNT -> {
                    long signed = CsvAmountParser.parseSignedPaise(getCell(record, header.amountIdx()));
                    if (signed == 0L) {
                        errors.add("Amount must not be zero");
                    } else if (signed < 0L) {
                        direction = Direction.DEBIT;
                        amountPaise = Math.negateExact(signed);
                    } else {
                        direction = Direction.CREDIT;
                        amountPaise = signed;
                    }
                }
                case AMOUNT_AND_DR_CR -> {
                    long positive = CsvAmountParser.parsePositivePaise(getCell(record, header.amountIdx()));
                    boolean isDebit = CsvAmountParser.parseDrCrIsDebit(getCell(record, header.drCrIdx()));
                    direction = isDebit ? Direction.DEBIT : Direction.CREDIT;
                    amountPaise = positive;
                }
            }
        } catch (IllegalArgumentException | ArithmeticException ex) {
            errors.add(ex.getMessage());
        }

        return new ParsedCsvRow(
                rowNumber,
                txDate,
                direction,
                amountPaise,
                rawNarration,
                List.copyOf(errors)
        );
    }

    private static String getCell(List<String> record, int idx) {
        if (idx < 0 || idx >= record.size() || record.get(idx) == null) {
            return "";
        }
        return record.get(idx);
    }

    private static boolean isBlankRecord(List<String> record) {
        for (String cell : record) {
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String normalizeHeader(String s) {
        if (s == null) {
            return "";
        }
        return s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ENGLISH);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private record HeaderDiscovery(
            int headerIndex,
            int preambleNonBlankCount,
            List<String> normalizedHeaderTokens,
            int dateIdx,
            int narrationIdx,
            Integer debitIdx,
            Integer creditIdx,
            Integer amountIdx,
            Integer drCrIdx
    ) {
    }
}
