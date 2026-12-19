package com.paisasync.api.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paisasync.api.csv.NarrationCleaner.CleanedNarration;
import org.junit.jupiter.api.Test;

class NarrationCleanerTest {

    private final NarrationCleaner cleaner = new NarrationCleaner();

    @Test
    void extractsMerchantFromUpiDrAndCrPatterns() {
        CleanedNarration dr = cleaner.clean("UPI/DR/123456789012/SWIGGY/HDFC/swiggy@okaxis");
        assertEquals("Swiggy", dr.merchant());
        assertEquals("UPI/DR/123456789012/SWIGGY/HDFC/swiggy@okaxis", dr.description());

        CleanedNarration cr = cleaner.clean("UPI-CR-987654321-ACME SOLUTIONS-ICICI");
        assertEquals("Acme Solutions", cr.merchant());
        assertEquals("UPI-CR-987654321-ACME SOLUTIONS-ICICI", cr.description());
    }

    @Test
    void extractsMerchantFromNeftImpsAndRtgsStrippingIfscAndRefNumbers() {
        CleanedNarration neft = cleaner.clean("NEFT CR-HDFC0000123-JOHN DOE-9876543210");
        assertEquals("John Doe", neft.merchant());

        CleanedNarration imps = cleaner.clean("IMPS/P2A/4321987654/RAHUL SHARMA/SBIN0001234");
        assertEquals("Rahul Sharma", imps.merchant());

        CleanedNarration rtgs = cleaner.clean("RTGS-UTIB0000001-VENDOR TECH PVT LTD-AX1234567890");
        assertEquals("Vendor Tech Pvt Ltd", rtgs.merchant());
    }

    @Test
    void cleansPosAndAtmNarrations() {
        CleanedNarration pos = cleaner.clean("POS 4111XXXX1111 STARBUCKS COFFEE");
        assertEquals("Starbucks Coffee", pos.merchant());

        CleanedNarration atm = cleaner.clean("ATM WDL 123456 HDFC BANK MUMBAI");
        assertEquals("ATM Withdrawal", atm.merchant());
        assertEquals("ATM WDL 123456 HDFC BANK MUMBAI", atm.description());
    }

    @Test
    void handlesUnknownOrBlankFallbackAndEnforcesLengthLimits() {
        CleanedNarration blank = cleaner.clean("   \n\t  ");
        assertEquals("Unknown Merchant", blank.merchant());
        assertEquals("", blank.description());

        CleanedNarration onlyNoise = cleaner.clean("UPI/DR/123456789/HDFC");
        assertFalse(onlyNoise.merchant().isBlank());

        String longNarration = "MERCHANT_" + "A".repeat(280);
        CleanedNarration longRes = cleaner.clean(longNarration);
        assertTrue(longRes.merchant().length() <= NarrationCleaner.MAX_MERCHANT_LENGTH);
        assertTrue(longRes.description().length() <= NarrationCleaner.MAX_DESCRIPTION_LENGTH);
        assertEquals(240, longRes.description().length());
    }
}
