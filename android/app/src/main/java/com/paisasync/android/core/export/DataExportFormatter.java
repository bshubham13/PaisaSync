package com.paisasync.android.core.export;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Formats PaisaSync financial entities into RFC-4180 CSV (UTF-8 BOM), ZIP, and JSON v1. */
public final class DataExportFormatter {

    public enum ExportScope {
        COMPLETE("complete"),
        TRANSACTIONS("transactions"),
        ACCOUNTS("accounts"),
        CATEGORIES("categories"),
        BUDGETS("budgets");

        private final String key;

        ExportScope(String key) {
            this.key = key;
        }

        public String getKey() {
            return key;
        }
    }

    public enum ExportFormat {
        CSV,
        JSON
    }

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final byte[] UTF8_BOM = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final Gson GSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();

    private DataExportFormatter() {
    }

    /** Formats integer paise as plain decimal INR with 2 decimal places (e.g. 1000 -> "10.00"). */
    public static String formatPaisePlainInr(long paise) {
        return BigDecimal.valueOf(paise)
                .divide(ONE_HUNDRED, 2, RoundingMode.UNNECESSARY)
                .toPlainString();
    }

    /** RFC-4180 CSV field escaping preserving backslashes and percent signs literally. */
    public static String escapeCsv(String raw) {
        if (raw == null) {
            return "";
        }
        boolean needsQuotes = raw.indexOf(',') >= 0
                || raw.indexOf('"') >= 0
                || raw.indexOf('\n') >= 0
                || raw.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return raw;
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    public static byte[] toUtf8BomBytes(String csvContent) {
        byte[] text = csvContent.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[UTF8_BOM.length + text.length];
        System.arraycopy(UTF8_BOM, 0, out, 0, UTF8_BOM.length);
        System.arraycopy(text, 0, out, UTF8_BOM.length, text.length);
        return out;
    }

    public static String transactionsCsv(
            List<Transaction> transactions,
            List<Account> accounts,
            List<Category> categories
    ) {
        Map<String, Account> accountMap = indexAccounts(accounts);
        Map<String, Category> categoryMap = indexCategories(categories);
        StringBuilder sb = new StringBuilder();
        sb.append("id,txDate,classification,legacyType,merchant,categoryName,categoryArchived,")
                .append("accountName,fromAccountName,toAccountName,amountInr,amountPaise,description\r\n");

        if (transactions != null) {
            for (Transaction tx : transactions) {
                Category cat = tx.getCategoryId() != null ? categoryMap.get(tx.getCategoryId()) : null;
                Account acc = tx.getAccountId() != null ? accountMap.get(tx.getAccountId()) : null;
                Account fromAcc = tx.getFromAccountId() != null ? accountMap.get(tx.getFromAccountId()) : null;
                Account toAcc = tx.getToAccountId() != null ? accountMap.get(tx.getToAccountId()) : null;

                appendRow(sb,
                        tx.getId(),
                        tx.getTxDate(),
                        tx.getClassification(),
                        tx.getLegacyType(),
                        tx.getMerchant(),
                        cat != null ? cat.getName() : "",
                        cat != null ? String.valueOf(cat.isArchived()) : "",
                        acc != null ? acc.getName() : "",
                        fromAcc != null ? fromAcc.getName() : "",
                        toAcc != null ? toAcc.getName() : "",
                        formatPaisePlainInr(tx.getAmountPaise()),
                        String.valueOf(tx.getAmountPaise()),
                        tx.getDescription()
                );
            }
        }
        return sb.toString();
    }

    public static String accountsCsv(List<Account> accounts) {
        StringBuilder sb = new StringBuilder();
        sb.append("id,name,type,openingBalanceInr,openingBalancePaise,balanceInr,balancePaise,transactionCount\r\n");
        if (accounts != null) {
            for (Account acc : accounts) {
                appendRow(sb,
                        acc.getId(),
                        acc.getName(),
                        acc.getType(),
                        formatPaisePlainInr(acc.getOpeningBalancePaise()),
                        String.valueOf(acc.getOpeningBalancePaise()),
                        formatPaisePlainInr(acc.getBalancePaise()),
                        String.valueOf(acc.getBalancePaise()),
                        String.valueOf(acc.getTransactionCount())
                );
            }
        }
        return sb.toString();
    }

    public static String categoriesCsv(List<Category> categories) {
        StringBuilder sb = new StringBuilder();
        sb.append("id,name,type,isBuiltIn,isArchived,inUse,iconKey,accentClass\r\n");
        if (categories != null) {
            for (Category cat : categories) {
                appendRow(sb,
                        cat.getId(),
                        cat.getName(),
                        cat.getType(),
                        String.valueOf(cat.isBuiltIn()),
                        String.valueOf(cat.isArchived()),
                        String.valueOf(cat.isInUse()),
                        cat.getIconKey(),
                        cat.getAccentClass()
                );
            }
        }
        return sb.toString();
    }

    public static String budgetsCsv(List<Budget> budgets, List<Category> categories) {
        Map<String, Category> categoryMap = indexCategories(categories);
        StringBuilder sb = new StringBuilder();
        sb.append("id,month,categoryName,categoryArchived,limitInr,limitPaise,spentInr,spentPaise,")
                .append("remainingInr,remainingPaise,percentUsed,status,transactionCount\r\n");
        if (budgets != null) {
            for (Budget b : budgets) {
                Category cat = b.getCategoryId() != null ? categoryMap.get(b.getCategoryId()) : null;
                appendRow(sb,
                        b.getId(),
                        b.getMonth(),
                        cat != null ? cat.getName() : "",
                        cat != null ? String.valueOf(cat.isArchived()) : "",
                        formatPaisePlainInr(b.getLimitPaise()),
                        String.valueOf(b.getLimitPaise()),
                        formatPaisePlainInr(b.getSpentPaise()),
                        String.valueOf(b.getSpentPaise()),
                        formatPaisePlainInr(b.getRemainingPaise()),
                        String.valueOf(b.getRemainingPaise()),
                        String.valueOf(b.getPercentUsed()),
                        b.getStatus(),
                        String.valueOf(b.getTransactionCount())
                );
            }
        }
        return sb.toString();
    }

    public static byte[] completeZipBytes(
            List<Transaction> transactions,
            List<Account> accounts,
            List<Category> categories,
            List<Budget> budgets
    ) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            writeZipEntry(zos, "transactions.csv",
                    toUtf8BomBytes(transactionsCsv(transactions, accounts, categories)));
            writeZipEntry(zos, "accounts.csv",
                    toUtf8BomBytes(accountsCsv(accounts)));
            writeZipEntry(zos, "categories.csv",
                    toUtf8BomBytes(categoriesCsv(categories)));
            writeZipEntry(zos, "budgets.csv",
                    toUtf8BomBytes(budgetsCsv(budgets, categories)));
        }
        return baos.toByteArray();
    }

    public static byte[] toJsonBytes(
            ExportScope scope,
            String exportedAtIso,
            String fromDate,
            String toDate,
            List<Account> accounts,
            List<Category> categories,
            List<Budget> budgets,
            List<Transaction> transactions
    ) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 1);
        root.put("exportedAt", exportedAtIso);
        root.put("snapshotConsistency", "best-effort-multi-endpoint");
        root.put("currency", "INR");

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("scope", scope.getKey());
        filters.put("fromDate", fromDate);
        filters.put("toDate", toDate);
        root.put("filters", filters);

        Map<String, Account> accountMap = indexAccounts(accounts);
        Map<String, Category> categoryMap = indexCategories(categories);

        if (scope == ExportScope.COMPLETE || scope == ExportScope.ACCOUNTS) {
            root.put("accounts", buildAccountsJson(accounts));
        }
        if (scope == ExportScope.COMPLETE || scope == ExportScope.CATEGORIES) {
            root.put("categories", buildCategoriesJson(categories));
        }
        if (scope == ExportScope.COMPLETE || scope == ExportScope.BUDGETS) {
            root.put("budgets", buildBudgetsJson(budgets, categoryMap));
        }
        if (scope == ExportScope.COMPLETE || scope == ExportScope.TRANSACTIONS) {
            root.put("transactions", buildTransactionsJson(transactions, accountMap, categoryMap));
        }

        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static List<Map<String, Object>> buildAccountsJson(List<Account> accounts) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (accounts == null) {
            return list;
        }
        for (Account a : accounts) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", a.getId());
            item.put("name", a.getName());
            item.put("type", a.getType());
            item.put("openingBalancePaise", a.getOpeningBalancePaise());
            item.put("balancePaise", a.getBalancePaise());
            item.put("transactionCount", a.getTransactionCount());
            list.add(item);
        }
        return list;
    }

    private static List<Map<String, Object>> buildCategoriesJson(List<Category> categories) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (categories == null) {
            return list;
        }
        for (Category c : categories) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", c.getId());
            item.put("code", c.getCode());
            item.put("name", c.getName());
            item.put("type", c.getType());
            item.put("isBuiltIn", c.isBuiltIn());
            item.put("isArchived", c.isArchived());
            item.put("inUse", c.isInUse());
            item.put("iconKey", c.getIconKey());
            item.put("accentClass", c.getAccentClass());
            list.add(item);
        }
        return list;
    }

    private static List<Map<String, Object>> buildBudgetsJson(
            List<Budget> budgets,
            Map<String, Category> categoryMap
    ) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (budgets == null) {
            return list;
        }
        for (Budget b : budgets) {
            Category cat = b.getCategoryId() != null ? categoryMap.get(b.getCategoryId()) : null;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", b.getId());
            item.put("month", b.getMonth());
            item.put("categoryId", b.getCategoryId());
            item.put("categoryName", cat != null ? cat.getName() : null);
            item.put("categoryArchived", cat != null ? cat.isArchived() : null);
            item.put("limitPaise", b.getLimitPaise());
            item.put("spentPaise", b.getSpentPaise());
            item.put("remainingPaise", b.getRemainingPaise());
            item.put("percentUsed", b.getPercentUsed());
            item.put("status", b.getStatus());
            item.put("transactionCount", b.getTransactionCount());
            list.add(item);
        }
        return list;
    }

    private static List<Map<String, Object>> buildTransactionsJson(
            List<Transaction> transactions,
            Map<String, Account> accountMap,
            Map<String, Category> categoryMap
    ) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (transactions == null) {
            return list;
        }
        for (Transaction t : transactions) {
            Category cat = t.getCategoryId() != null ? categoryMap.get(t.getCategoryId()) : null;
            Account acc = t.getAccountId() != null ? accountMap.get(t.getAccountId()) : null;
            Account fromAcc = t.getFromAccountId() != null ? accountMap.get(t.getFromAccountId()) : null;
            Account toAcc = t.getToAccountId() != null ? accountMap.get(t.getToAccountId()) : null;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", t.getId());
            item.put("txDate", t.getTxDate());
            item.put("classification", t.getClassification());
            item.put("legacyType", t.getLegacyType());
            item.put("merchant", t.getMerchant());
            item.put("categoryId", t.getCategoryId());
            item.put("categoryName", cat != null ? cat.getName() : null);
            item.put("categoryArchived", cat != null ? cat.isArchived() : null);
            item.put("accountId", t.getAccountId());
            item.put("accountName", acc != null ? acc.getName() : null);
            item.put("fromAccountId", t.getFromAccountId());
            item.put("fromAccountName", fromAcc != null ? fromAcc.getName() : null);
            item.put("toAccountId", t.getToAccountId());
            item.put("toAccountName", toAcc != null ? toAcc.getName() : null);
            item.put("amountPaise", t.getAmountPaise());
            item.put("description", t.getDescription());
            list.add(item);
        }
        return list;
    }

    private static void writeZipEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zos.putNextEntry(entry);
        zos.write(data);
        zos.closeEntry();
    }

    private static void appendRow(StringBuilder sb, String... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(fields[i]));
        }
        sb.append("\r\n");
    }

    private static Map<String, Account> indexAccounts(List<Account> accounts) {
        Map<String, Account> map = new HashMap<>();
        if (accounts != null) {
            for (Account a : accounts) {
                map.put(a.getId(), a);
            }
        }
        return map;
    }

    private static Map<String, Category> indexCategories(List<Category> categories) {
        Map<String, Category> map = new HashMap<>();
        if (categories != null) {
            for (Category c : categories) {
                map.put(c.getId(), c);
            }
        }
        return map;
    }
}
