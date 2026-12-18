package com.paisasync.android.core.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MoneyFormatTest {

    @Test
    public void parseInrToPaiseHandlesValidInputs() {
        assertEquals(0L, MoneyFormat.parseInrToPaise("0"));
        assertEquals(1999L, MoneyFormat.parseInrToPaise("19.99"));
        assertEquals(12500050L, MoneyFormat.parseInrToPaise("₹1,25,000.50"));
        assertEquals(-48625L, MoneyFormat.parseInrToPaise("-486.25"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void parseInrToPaiseRejectsMoreThanTwoDecimals() {
        MoneyFormat.parseInrToPaise("10.125");
    }

    @Test(expected = IllegalArgumentException.class)
    public void parseInrToPaiseRejectsBlank() {
        MoneyFormat.parseInrToPaise("   ");
    }

    @Test
    public void formatPaiseFormatsIntegerAndDecimalValues() {
        String whole = MoneyFormat.formatPaise(100000L);
        String decimal = MoneyFormat.formatPaise(125050L);
        assertTrue(whole.contains("1,000"));
        assertTrue(decimal.contains("1,250.50"));
    }
}
