package com.paisasync.api.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CsvDateParserTest {

    @Test
    void parsesAllSupportedFormatsStrictly() {
        LocalDate expected = LocalDate.of(2026, 12, 19);
        assertEquals(expected, CsvDateParser.parse("19/12/2026", null));
        assertEquals(expected, CsvDateParser.parse("19-12-2026", null));
        assertEquals(expected, CsvDateParser.parse("19-Dec-2026", null));
        assertEquals(expected, CsvDateParser.parse("19-DEC-2026", null));
        assertEquals(expected, CsvDateParser.parse("2026-12-19", null));
        assertEquals(expected, CsvDateParser.parse("19/12/26", null));
        assertEquals(expected, CsvDateParser.parse("19-Dec-2026", "dd-MMM-yyyy"));
    }

    @Test
    void rejectsInvalidCalendarDatesAndMismatchedFormats() {
        assertThrows(IllegalArgumentException.class, () -> CsvDateParser.parse("31/02/2026", null));
        assertThrows(IllegalArgumentException.class, () -> CsvDateParser.parse("30-02-2026", null));
        assertThrows(IllegalArgumentException.class, () -> CsvDateParser.parse("31/02/26", null));
        assertThrows(IllegalArgumentException.class, () -> CsvDateParser.parse("2026/12/19", null));
        assertThrows(IllegalArgumentException.class, () -> CsvDateParser.parse("19-12-2026", "dd/MM/yyyy"));
        assertThrows(IllegalArgumentException.class, () -> CsvDateParser.parse("", null));
    }
}
