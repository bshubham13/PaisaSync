package com.paisasync.api.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CsvAmountParserTest {

    @Test
    void parsesCurrencyPrefixesGroupingCommasAndTwoDecimals() {
        assertEquals(123450L, CsvAmountParser.parsePositivePaise("₹ 1,234.50"));
        assertEquals(123450L, CsvAmountParser.parsePositivePaise("INR 1,234.5"));
        assertEquals(123400L, CsvAmountParser.parsePositivePaise("Rs. 1,234"));
        assertEquals(-45075L, CsvAmountParser.parseSignedPaise("(₹450.75)"));
        assertEquals(-9900L, CsvAmountParser.parseSignedPaise("-99.00"));
        assertEquals(9900L, CsvAmountParser.parseSignedPaise("+99"));
    }

    @Test
    void rejectsMoreThanTwoDecimalsZeroAndOverflow() {
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parsePositivePaise("10.123"));
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parsePositivePaise("0.00"));
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parsePositivePaise("-5.00"));
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parsePositivePaise("999999999999999999.99"));
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parseSignedPaise("abc"));
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parseSignedPaise(""));
    }

    @Test
    void parsesDrCrIndicatorsStrictly() {
        assertTrue(CsvAmountParser.parseDrCrIsDebit("DR"));
        assertTrue(CsvAmountParser.parseDrCrIsDebit("Debit"));
        assertFalse(CsvAmountParser.parseDrCrIsDebit("Cr"));
        assertFalse(CsvAmountParser.parseDrCrIsDebit("Credit"));
        assertThrows(IllegalArgumentException.class, () -> CsvAmountParser.parseDrCrIsDebit("X"));
    }
}
