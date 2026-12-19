package com.paisasync.api.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.csv.ParsedCsvStatement.Direction;
import com.paisasync.api.csv.ParsedCsvStatement.ParsedCsvRow;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CsvStatementParserTest {

    private final CsvStatementParser parser = new CsvStatementParser();

    @Test
    void parsesCommaDelimiterBomQuotedCommasEscapedQuotesAndMultilineNarration() {
        String csv = "\uFEFFDate,Narration,Debit,Credit\r\n"
                + "19/12/2026,\"UPI/DR/123, \"\"SWIGGY\"\"\nORDER 42\",450.50,\r\n"
                + "20-Dec-2026,\"SALARY, DEC 2026\",,\"₹ 45,000.00\"\r\n";

        CsvColumnMapping mapping = CsvColumnMapping.genericSplit("Date", "Narration", "Debit", "Credit");
        ParsedCsvStatement result = parser.parse(csv.getBytes(StandardCharsets.UTF_8), mapping);

        assertEquals(',', result.detectedDelimiter());
        assertEquals(1, result.headerRowNumber());
        assertEquals(0, result.ignoredSummaryRows());
        assertEquals(2, result.rows().size());

        ParsedCsvRow row1 = result.rows().get(0);
        assertTrue(row1.isValid());
        assertEquals(LocalDate.of(2026, 12, 19), row1.txDate());
        assertEquals(Direction.DEBIT, row1.direction());
        assertEquals(45050L, row1.amountPaise());
        assertEquals("UPI/DR/123, \"SWIGGY\"\nORDER 42", row1.rawNarration());

        ParsedCsvRow row2 = result.rows().get(1);
        assertTrue(row2.isValid());
        assertEquals(LocalDate.of(2026, 12, 20), row2.txDate());
        assertEquals(Direction.CREDIT, row2.direction());
        assertEquals(4_500_000L, row2.amountPaise());
    }

    @Test
    void detectsSemicolonAndTabDelimiters() {
        String semiCsv = "Date;Narration;Amount\n19-12-2026;Coffee;-150.00\n20-12-2026;Refund;+150.00\n";
        CsvColumnMapping signedMapping = CsvColumnMapping.genericSigned("Date", "Narration", "Amount");
        ParsedCsvStatement semiRes = parser.parse(semiCsv.getBytes(StandardCharsets.UTF_8), signedMapping);
        assertEquals(';', semiRes.detectedDelimiter());
        assertEquals(2, semiRes.rows().size());
        assertEquals(Direction.DEBIT, semiRes.rows().get(0).direction());
        assertEquals(Direction.CREDIT, semiRes.rows().get(1).direction());

        String tabCsv = "Date\tNarration\tAmount\tType\n2026-12-19\tGrocery\t999.25\tDR\n2026-12-20\tCashback\t50\tCR\n";
        CsvColumnMapping drCrMapping = CsvColumnMapping.genericAmountAndDrCr("Date", "Narration", "Amount", "Type");
        ParsedCsvStatement tabRes = parser.parse(tabCsv.getBytes(StandardCharsets.UTF_8), drCrMapping);
        assertEquals('\t', tabRes.detectedDelimiter());
        assertEquals(2, tabRes.rows().size());
        assertEquals(99925L, tabRes.rows().get(0).amountPaise());
        assertEquals(Direction.CREDIT, tabRes.rows().get(1).direction());
    }

    @Test
    void discoversHeaderAfterMetadataPreambleAndSkipsRepeatedHeadersAndSummaryRows() {
        String csv = """
                Account Number: 1234567890
                Statement Period: 01/12/2026 to 19/12/2026

                Date,Narration,Debit,Credit
                ,Opening Balance,,50000.00
                15/12/2026,B/F Balance,,50000.00
                16/12/2026,Swiggy Order,250.00,
                Date,Narration,Debit,Credit
                ----,----,----,----
                17/12/2026,C/F Balance,250.00,
                ,TOTAL,250.00,0.00
                Page 1 of 2,,,
                ,Closing Balance,,49750.00
                """;

        CsvColumnMapping mapping = CsvColumnMapping.genericSplit("Date", "Narration", "Debit", "Credit");
        ParsedCsvStatement result = parser.parse(csv.getBytes(StandardCharsets.UTF_8), mapping);

        assertEquals(4, result.headerRowNumber());
        assertEquals(1, result.rows().size());
        assertEquals("Swiggy Order", result.rows().get(0).rawNarration());
        assertEquals(25000L, result.rows().get(0).amountPaise());
        // 2 preamble non-blank + 8 ignored post-header lines (opening, B/F, repeated header, ----, C/F, TOTAL, Page 1 of 2, closing)
        assertEquals(10, result.ignoredSummaryRows());
    }

    @Test
    void capturesInvalidRowDatesAndAmountsWithoutCrashingValidRows() {
        String csv = """
                Date,Narration,Debit,Credit
                31/02/2026,Bad Date Row,100.00,
                19/12/2026,Too Many Decimals,10.123,
                19/12/2026,Valid Row,150.00,
                """;

        CsvColumnMapping mapping = CsvColumnMapping.genericSplit("Date", "Narration", "Debit", "Credit");
        ParsedCsvStatement result = parser.parse(csv.getBytes(StandardCharsets.UTF_8), mapping);

        assertEquals(3, result.rows().size());
        assertFalse(result.rows().get(0).isValid());
        assertFalse(result.rows().get(1).isValid());
        assertTrue(result.rows().get(2).isValid());
    }

    @Test
    void rejectsMalformedQuotesNullBytesInvalidEncodingAndLimits() {
        CsvColumnMapping mapping = CsvColumnMapping.genericSplit("Date", "Narration", "Debit", "Credit");

        DomainException unclosedQuote = assertThrows(DomainException.class, () ->
                parser.parse("Date,Narration,Debit,Credit\n19/12/2026,\"Unclosed,100,".getBytes(StandardCharsets.UTF_8), mapping));
        assertEquals("malformed-csv", unclosedQuote.getCode());

        DomainException trailingChar = assertThrows(DomainException.class, () ->
                parser.parse("Date,Narration,Debit,Credit\n19/12/2026,\"Closed\"abc,100,".getBytes(StandardCharsets.UTF_8), mapping));
        assertEquals("malformed-csv", trailingChar.getCode());

        DomainException nullByte = assertThrows(DomainException.class, () ->
                parser.parse(new byte[]{'a', 0x00, 'b'}, mapping));
        assertEquals("invalid-csv-encoding", nullByte.getCode());

        DomainException badUtf8 = assertThrows(DomainException.class, () ->
                parser.parse(new byte[]{(byte) 0xFF, (byte) 0xFE, 0x41, 0x00}, mapping));
        assertEquals("invalid-csv-encoding", badUtf8.getCode());

        DomainException tooLarge = assertThrows(DomainException.class, () ->
                parser.parse("Date,Narration,Debit,Credit\n19/12/2026,Test,10,".getBytes(StandardCharsets.UTF_8),
                        mapping, 10, 100));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, tooLarge.getStatus());

        DomainException tooManyRows = assertThrows(DomainException.class, () ->
                parser.parse("Date,Narration,Debit,Credit\n19/12/2026,R1,10,\n19/12/2026,R2,20,".getBytes(StandardCharsets.UTF_8),
                        mapping, 1024, 2));
        assertEquals("csv-row-limit-exceeded", tooManyRows.getCode());
    }
}
