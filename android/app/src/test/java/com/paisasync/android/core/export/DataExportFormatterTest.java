package com.paisasync.android.core.export;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.paisasync.android.core.export.DataExportFormatter.ExportScope;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.Test;

public class DataExportFormatterTest {

    @Test
    public void formatPaisePlainInr_usesPlainDecimalWithoutCurrencySymbol() {
        assertEquals("0.00", DataExportFormatter.formatPaisePlainInr(0L));
        assertEquals("10.00", DataExportFormatter.formatPaisePlainInr(1000L));
        assertEquals("12345.67", DataExportFormatter.formatPaisePlainInr(1234567L));
        assertEquals("-55.05", DataExportFormatter.formatPaisePlainInr(-5505L));
    }

    @Test
    public void escapeCsv_handlesCommasQuotesNewlinesAndPreservesBackslashAndPercent() {
        assertEquals("", DataExportFormatter.escapeCsv(null));
        assertEquals("100% Organic", DataExportFormatter.escapeCsv("100% Organic"));
        assertEquals("Back\\slash Store", DataExportFormatter.escapeCsv("Back\\slash Store"));
        assertEquals("\"Milk, Eggs\"", DataExportFormatter.escapeCsv("Milk, Eggs"));
        assertEquals("\"Say \"\"Hi\"\"\"", DataExportFormatter.escapeCsv("Say \"Hi\""));
        assertEquals("\"Line1\nLine2\"", DataExportFormatter.escapeCsv("Line1\nLine2"));
    }

    @Test
    public void toUtf8BomBytes_prependsUtf8Bom() {
        byte[] bytes = DataExportFormatter.toUtf8BomBytes("id,name\r\n");
        assertTrue(bytes.length > 3);
        assertArrayEquals(
                new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                Arrays.copyOf(bytes, 3)
        );
        assertEquals("id,name\r\n", new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8));
    }

    @Test
    public void transactionsCsv_resolvesArchivedCategoryTransferAndLoanReceived() {
        Account bank = new Account("acc-1", "HDFC Bank", "bank", 100000L, 125000L, 3L);
        Account cash = new Account("acc-2", "Cash Wallet", "cash", 5000L, 15000L, 1L);
        Category archivedFood = new Category(
                "cat-1", "food", "Old Groceries", "expense", false, true, "tag", "accent", true);

        Transaction expense = new Transaction(
                "tx-1", Transaction.EXPENSE, Transaction.LEGACY_DEBIT, 5500L,
                "100% Organic", "2026-12-10", "cat-1", "acc-1", null, null, "Back\\slash Store, aisle 2"
        );
        Transaction transfer = new Transaction(
                "tx-2", Transaction.TRANSFER, Transaction.LEGACY_DEBIT, 10000L,
                "ATM Withdrawal", "2026-12-11", null, null, "acc-1", "acc-2", null
        );
        Transaction loan = new Transaction(
                "tx-3", Transaction.LOAN_RECEIVED, Transaction.LEGACY_CREDIT, 20000L,
                "Friend Repay", "2026-12-12", null, "acc-1", null, null, "Loan"
        );

        String csv = DataExportFormatter.transactionsCsv(
                Arrays.asList(expense, transfer, loan),
                Arrays.asList(bank, cash),
                Collections.singletonList(archivedFood)
        );

        assertTrue(csv.contains("id,txDate,classification,legacyType,merchant,categoryName,categoryArchived,"
                + "accountName,fromAccountName,toAccountName,amountInr,amountPaise,description\r\n"));
        assertTrue(csv.contains(
                "tx-1,2026-12-10,EXPENSE,debit,100% Organic,Old Groceries,true,HDFC Bank,,,55.00,5500,\"Back\\slash Store, aisle 2\"\r\n"));
        assertTrue(csv.contains(
                "tx-2,2026-12-11,TRANSFER,debit,ATM Withdrawal,,,,HDFC Bank,Cash Wallet,100.00,10000,\r\n"));
        assertTrue(csv.contains(
                "tx-3,2026-12-12,LOAN_RECEIVED,credit,Friend Repay,,,HDFC Bank,,,200.00,20000,Loan\r\n"));
        assertFalse(csv.contains("₹"));
    }

    @Test
    public void completeZipBytes_containsAllFourBomCsvFiles() throws Exception {
        Account acc = new Account("acc-1", "Bank", "bank", 1000L, 4500L, 1L);
        Category cat = new Category("cat-1", "groceries", "Groceries", "expense", true, false, "cart", "pos", true);
        Budget budget = new Budget("b-1", "2026-12", "cat-1", 50000L, 5500L, 44500L, 11.0, "on_track", 1L);
        Transaction tx = new Transaction(
                "tx-1", Transaction.EXPENSE, Transaction.LEGACY_DEBIT, 5500L,
                "100% Organic", "2026-12-10", "cat-1", "acc-1", null, null, null);

        byte[] zipBytes = DataExportFormatter.completeZipBytes(
                Collections.singletonList(tx),
                Collections.singletonList(acc),
                Collections.singletonList(cat),
                Collections.singletonList(budget)
        );

        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.put(entry.getName(), zis.readAllBytes());
            }
        }

        assertEquals(4, entries.size());
        assertTrue(entries.containsKey("transactions.csv"));
        assertTrue(entries.containsKey("accounts.csv"));
        assertTrue(entries.containsKey("categories.csv"));
        assertTrue(entries.containsKey("budgets.csv"));

        for (byte[] content : entries.values()) {
            assertArrayEquals(
                    new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                    Arrays.copyOf(content, 3)
            );
        }
        String txCsv = new String(entries.get("transactions.csv"), 3, entries.get("transactions.csv").length - 3,
                StandardCharsets.UTF_8);
        assertTrue(txCsv.contains("100% Organic"));
        assertTrue(txCsv.contains(",55.00,5500,"));
    }

    @Test
    public void toJsonBytes_preservesSchemaMetadataIntegerPaiseAndEmptyLists() {
        Account acc = new Account("acc-1", "Bank", "bank", 1000L, 4500L, 1L);
        Category cat = new Category("cat-1", "groceries", "Groceries", "expense", true, true, "cart", "pos", true);
        Transaction tx = new Transaction(
                "tx-1", Transaction.LOAN_RECEIVED, Transaction.LEGACY_CREDIT, 20000L,
                "Back\\slash Store", "2026-12-01", null, "acc-1", null, null, null);

        byte[] jsonBytes = DataExportFormatter.toJsonBytes(
                ExportScope.COMPLETE,
                "2026-12-19T12:00:00Z",
                "2026-12-01",
                "2026-12-31",
                Collections.singletonList(acc),
                Collections.singletonList(cat),
                Collections.emptyList(),
                Collections.singletonList(tx)
        );

        JsonObject root = new Gson().fromJson(
                new String(jsonBytes, StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(1, root.get("schemaVersion").getAsInt());
        assertEquals("best-effort-multi-endpoint", root.get("snapshotConsistency").getAsString());
        assertEquals("INR", root.get("currency").getAsString());

        JsonObject filters = root.getAsJsonObject("filters");
        assertEquals("complete", filters.get("scope").getAsString());
        assertEquals("2026-12-01", filters.get("fromDate").getAsString());
        assertEquals("2026-12-31", filters.get("toDate").getAsString());

        JsonArray txs = root.getAsJsonArray("transactions");
        assertEquals(1, txs.size());
        JsonObject txObj = txs.get(0).getAsJsonObject();
        assertEquals(20000L, txObj.get("amountPaise").getAsLong());
        assertEquals("LOAN_RECEIVED", txObj.get("classification").getAsString());
        assertEquals("Back\\slash Store", txObj.get("merchant").getAsString());

        JsonArray budgets = root.getAsJsonArray("budgets");
        assertNotNull(budgets);
        assertEquals(0, budgets.size());

        List<Category> emptyCats = Collections.emptyList();
        String headerOnlyCsv = DataExportFormatter.categoriesCsv(emptyCats);
        assertEquals("id,name,type,isBuiltIn,isArchived,inUse,iconKey,accentClass\r\n", headerOnlyCsv);
    }
}
