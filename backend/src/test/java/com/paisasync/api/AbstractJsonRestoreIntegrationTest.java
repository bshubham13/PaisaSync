package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.account.AccountRequest;
import com.paisasync.api.account.AccountService;
import com.paisasync.api.account.AccountType;
import com.paisasync.api.budget.BudgetRequest;
import com.paisasync.api.budget.BudgetService;
import com.paisasync.api.category.CategoryService;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.category.CreateCategoryRequest;
import com.paisasync.api.transaction.LegacyTransactionType;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionRequest;
import com.paisasync.api.transaction.TransactionService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
abstract class AbstractJsonRestoreIntegrationTest {

    private static final UUID BUILTIN_GROCERIES = UUID.fromString("10000000-0000-0000-0000-000000000006");
    private static final UUID BUILTIN_SALARY = UUID.fromString("20000000-0000-0000-0000-000000000001");

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected AccountService accountService;

    @Autowired
    protected CategoryService categoryService;

    @Autowired
    protected TransactionService transactionService;

    @Autowired
    protected BudgetService budgetService;

    @BeforeEach
    void cleanNonSeedTestData() {
        String dbName = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        assertThat(dbName).isNotEqualToIgnoringCase("paisasync");

        jdbcTemplate.update("DELETE FROM import_preview_tokens");
        jdbcTemplate.update("DELETE FROM imported_row_fingerprints");
        jdbcTemplate.update("DELETE FROM import_batches");
        jdbcTemplate.update("DELETE FROM budgets");
        jdbcTemplate.update("DELETE FROM transactions");
        jdbcTemplate.update("DELETE FROM accounts");
        jdbcTemplate.update("DELETE FROM categories WHERE is_built_in = FALSE");
    }

    @Test
    void fullRestoreIgnoresDerivedFieldsPreservesUuidsAndIsIdempotentOnRepeatAndTokenRetry() throws Exception {
        String backupJson = fullSampleBackupJson(
                "31000000-0000-0000-0000-000000000001",
                "31000000-0000-0000-0000-000000000002",
                "32000000-0000-0000-0000-000000000001"
        );
        MockMultipartFile file = jsonFile(backupJson);

        // Preview performs zero DB writes
        MvcResult previewRes = mockMvc.perform(multipart("/api/v1/import/json/preview").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.canCommitDirectly").value(true))
                .andExpect(jsonPath("$.summary.createCount").value(8))
                .andReturn();

        assertThat(countRows("accounts")).isZero();
        assertThat(countRows("transactions")).isZero();
        assertThat(countRows("budgets")).isZero();
        assertThat(countRows("import_batches")).isZero();

        JsonNode previewNode = objectMapper.readTree(previewRes.getResponse().getContentAsString());
        String previewToken = previewNode.get("previewToken").asText();

        // Commit
        String commitJson = "{\"previewToken\":\"" + previewToken + "\",\"conflictResolutions\":[]}";
        MvcResult commitRes = mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart(commitJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(false))
                .andExpect(jsonPath("$.created.categories").value(1))
                .andExpect(jsonPath("$.created.accounts").value(2))
                .andExpect(jsonPath("$.created.transactions").value(4))
                .andExpect(jsonPath("$.created.budgets").value(1))
                .andReturn();

        String batchId = objectMapper.readTree(commitRes.getResponse().getContentAsString())
                .get("batchId").asText();

        // Derived balances/analytics must be computed from ledger, ignoring fake 99999999 in backup
        mockMvc.perform(get("/api/v1/analytics/overview").param("timeframe", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incomePaise").value(500000))
                .andExpect(jsonPath("$.expensesPaise").value(12000))
                .andExpect(jsonPath("$.transactionCount").value(2));

        // Token retry after timeout returns original batchId with alreadyCommitted=true
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart(commitJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(true))
                .andExpect(jsonPath("$.batchId").value(batchId));

        // Re-preview & re-commit same file -> all SKIP_IDENTICAL, 0 created
        MvcResult repeatPreview = mockMvc.perform(multipart("/api/v1/import/json/preview").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.createCount").value(0))
                .andExpect(jsonPath("$.summary.skipIdenticalCount").value(9))
                .andReturn();
        String token2 = objectMapper.readTree(repeatPreview.getResponse().getContentAsString())
                .get("previewToken").asText();
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + token2 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(false))
                .andExpect(jsonPath("$.created.transactions").value(0))
                .andExpect(jsonPath("$.skipped.transactions").value(4));
    }

    @Test
    void concurrentIdenticalAndDifferentPreviewTokensNeverDuplicateRecords() throws Exception {
        MockMultipartFile file = jsonFile(fullSampleBackupJson(
                "31000000-0000-0000-0000-000000000011",
                "31000000-0000-0000-0000-000000000012",
                "32000000-0000-0000-0000-000000000011"
        ));

        MvcResult p1 = mockMvc.perform(multipart("/api/v1/import/json/preview").file(file))
                .andExpect(status().isOk()).andReturn();
        MvcResult p2 = mockMvc.perform(multipart("/api/v1/import/json/preview").file(file))
                .andExpect(status().isOk()).andReturn();
        String tok1 = objectMapper.readTree(p1.getResponse().getContentAsString()).get("previewToken").asText();
        String tok2 = objectMapper.readTree(p2.getResponse().getContentAsString()).get("previewToken").asText();

        // Race 2 threads with the SAME previewToken (tok1)
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate1 = new CountDownLatch(1);
        List<Callable<Integer>> sameTokenTasks = List.of(
                () -> {
                    gate1.await();
                    return mockMvc.perform(multipart("/api/v1/import/json/commit")
                                    .file(file)
                                    .file(reqPart("{\"previewToken\":\"" + tok1 + "\",\"conflictResolutions\":[]}")))
                            .andReturn().getResponse().getStatus();
                },
                () -> {
                    gate1.await();
                    return mockMvc.perform(multipart("/api/v1/import/json/commit")
                                    .file(file)
                                    .file(reqPart("{\"previewToken\":\"" + tok1 + "\",\"conflictResolutions\":[]}")))
                            .andReturn().getResponse().getStatus();
                }
        );
        List<Future<Integer>> sameRes = new ArrayList<>();
        for (Callable<Integer> c : sameTokenTasks) {
            sameRes.add(pool.submit(c));
        }
        gate1.countDown();
        for (Future<Integer> f : sameRes) {
            assertThat(f.get()).isEqualTo(200);
        }
        assertThat(countRows("transactions")).isEqualTo(4);

        // Now tok2 (issued before tok1 committed) must fail with 409 workspace-changed-since-preview
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + tok2 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));

        pool.shutdownNow();
    }

    @Test
    void concurrentCrudWritesInvalidateStalePreviewAndNeverCausePartialRestore() throws Exception {
        MockMultipartFile file = jsonFile(fullSampleBackupJson(
                "31000000-0000-0000-0000-000000000021",
                "31000000-0000-0000-0000-000000000022",
                "32000000-0000-0000-0000-000000000021"
        ));

        // 1. Account CRUD change between preview and commit -> 409
        String t1 = previewToken(file);
        var acc = accountService.createAccount(new AccountRequest("Live Bank", AccountType.bank, 1000L));
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + t1 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));

        // 2. Category archive toggle between preview and commit -> 409
        var cat = categoryService.createCategory(new CreateCategoryRequest("Live Cat", CategoryType.expense, null, null));
        String t2 = previewToken(file);
        categoryService.archiveCategory(cat.id());
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + t2 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));

        // 3. Transaction INSERT & Budget INSERT between preview and commit -> 409
        String t3 = previewToken(file);
        var tx = transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.EXPENSE, LegacyTransactionType.debit, 500L, "Coffee",
                LocalDate.of(2026, 12, 1), BUILTIN_GROCERIES, acc.id(), null, null, null));
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + t3 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));

        String t4 = previewToken(file);
        budgetService.createBudget(new BudgetRequest("2026-12", BUILTIN_GROCERIES, 50000L));
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + t4 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));

        // 4. Transaction DELETE between preview and commit -> 409
        String t5 = previewToken(file);
        transactionService.deleteTransaction(tx.id());
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(file)
                        .file(reqPart("{\"previewToken\":\"" + t5 + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));

        // 5. Real concurrent thread racing TransactionService.createTransaction against commitJsonRestore
        String t6 = previewToken(file);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Future<Integer> commitFuture = pool.submit(() -> {
            gate.await();
            return mockMvc.perform(multipart("/api/v1/import/json/commit")
                            .file(file)
                            .file(reqPart("{\"previewToken\":\"" + t6 + "\",\"conflictResolutions\":[]}")))
                    .andReturn().getResponse().getStatus();
        });
        Future<Boolean> crudFuture = pool.submit(() -> {
            gate.await();
            try {
                transactionService.createTransaction(new TransactionRequest(
                        TransactionClassification.EXPENSE, LegacyTransactionType.debit, 700L, "Race",
                        LocalDate.of(2026, 12, 2), BUILTIN_GROCERIES, acc.id(), null, null, null));
                return true;
            } catch (Exception ex) {
                return false;
            }
        });
        gate.countDown();
        int commitStatus = commitFuture.get();
        boolean crudCommitted = crudFuture.get();
        pool.shutdownNow();

        assertThat(commitStatus).isIn(200, 409);
        if (commitStatus == 200) {
            assertThat(countRows("transactions")).isEqualTo(crudCommitted ? 5 : 4);
        } else {
            assertThat(countRows("transactions")).isEqualTo(crudCommitted ? 1 : 0);
        }
    }

    @Test
    void invalidLastRecordRollsBackEntireRestoreAtomicallyAndConflictResolutionsWork() throws Exception {
        // Atomic rollback on invalid transaction at end of backup
        String brokenBackup = """
                {
                  "schemaVersion": 1,
                  "currency": "INR",
                  "accounts": [
                    { "id": "31000000-0000-0000-0000-000000000031", "name": "Atomic Bank", "type": "bank", "openingBalancePaise": 1000 }
                  ],
                  "categories": [
                    { "id": "32000000-0000-0000-0000-000000000031", "name": "Atomic Cat", "type": "expense", "isBuiltIn": false, "isArchived": false }
                  ],
                  "transactions": [
                    {
                      "id": "33000000-0000-0000-0000-000000000031",
                      "txDate": "2026-12-01",
                      "classification": "EXPENSE",
                      "amountPaise": 0,
                      "merchant": "Invalid Zero",
                      "accountId": "31000000-0000-0000-0000-000000000031",
                      "categoryId": "32000000-0000-0000-0000-000000000031"
                    }
                  ],
                  "budgets": []
                }
                """;
        MockMultipartFile badFile = jsonFile(brokenBackup);
        String badToken = previewToken(badFile);
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(badFile)
                        .file(reqPart("{\"previewToken\":\"" + badToken + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-backup-record"));
        assertThat(countRows("accounts")).isZero();
        assertThat(countRows("categories WHERE is_built_in = FALSE")).isZero();
        assertThat(countRows("transactions")).isZero();

        // Name collision resolution: RENAME_INCOMING + budget REPLACE_LIMIT
        var existingAcc = accountService.createAccount(new AccountRequest("Main Bank", AccountType.bank, 1000L));
        budgetService.createBudget(new BudgetRequest("2026-12", BUILTIN_GROCERIES, 10000L));

        String conflictBackup = """
                {
                  "schemaVersion": 1,
                  "currency": "INR",
                  "accounts": [
                    { "id": "31000000-0000-0000-0000-000000000041", "name": "Main Bank", "type": "bank", "openingBalancePaise": 2000 }
                  ],
                  "categories": [],
                  "transactions": [],
                  "budgets": [
                    { "id": "34000000-0000-0000-0000-000000000041", "month": "2026-12", "categoryId": "10000000-0000-0000-0000-000000000006", "limitPaise": 25000 }
                  ]
                }
                """;
        MockMultipartFile conflictFile = jsonFile(conflictBackup);
        String conflictToken = previewToken(conflictFile);

        // Unresolved conflict -> 409
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(conflictFile)
                        .file(reqPart("{\"previewToken\":\"" + conflictToken + "\",\"conflictResolutions\":[]}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("unresolved-restore-conflict"));

        // Resolve via RENAME_INCOMING + REPLACE_LIMIT -> 200
        String resolvedReq = """
                {
                  "previewToken": "%s",
                  "conflictResolutions": [
                    { "entityType": "ACCOUNT", "incomingId": "31000000-0000-0000-0000-000000000041", "action": "RENAME_INCOMING", "newName": "Restored Bank" },
                    { "entityType": "BUDGET", "incomingId": "34000000-0000-0000-0000-000000000041", "action": "REPLACE_LIMIT" }
                  ]
                }
                """.formatted(conflictToken);
        mockMvc.perform(multipart("/api/v1/import/json/commit")
                        .file(conflictFile)
                        .file(reqPart(resolvedReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved.accounts").value(1))
                .andExpect(jsonPath("$.resolved.budgets").value(1));

        assertThat(countRows("accounts")).isEqualTo(2);
        assertThat(existingAcc.id()).isNotNull();
    }

    private String previewToken(MockMultipartFile file) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/v1/import/json/preview").file(file))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("previewToken").asText();
    }

    private int countRows(String tableClause) {
        Integer n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableClause, Integer.class);
        return n == null ? 0 : n;
    }

    private static MockMultipartFile jsonFile(String json) {
        return new MockMultipartFile(
                "file", "backup.json", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));
    }

    private static MockMultipartFile reqPart(String json) {
        return new MockMultipartFile(
                "request", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));
    }

    private static String fullSampleBackupJson(String acc1, String acc2, String customCat) {
        return """
                {
                  "schemaVersion": 1,
                  "exportedAt": "2026-12-19T12:00:00Z",
                  "snapshotConsistency": "best-effort-multi-endpoint",
                  "currency": "INR",
                  "filters": { "scope": "complete", "fromDate": null, "toDate": null },
                  "accounts": [
                    { "id": "%s", "name": "Bank A", "type": "bank", "openingBalancePaise": 100000, "balancePaise": 99999999, "transactionCount": 99 },
                    { "id": "%s", "name": "Wallet B", "type": "cash", "openingBalancePaise": 5000, "balancePaise": 99999999, "transactionCount": 99 }
                  ],
                  "categories": [
                    { "id": "%s", "name": "Archived Trip", "type": "expense", "isBuiltIn": false, "isArchived": true, "iconKey": "plane", "accentClass": "bg-info/10 text-info" },
                    { "id": "%s", "code": "salary", "name": "Salary", "type": "income", "isBuiltIn": true, "isArchived": false }
                  ],
                  "transactions": [
                    { "id": "33000000-0000-0000-0000-000000000101", "txDate": "2026-12-01", "classification": "INCOME", "legacyType": "credit", "merchant": "Employer", "categoryId": "%s", "accountId": "%s", "amountPaise": 500000, "description": "Pay" },
                    { "id": "33000000-0000-0000-0000-000000000102", "txDate": "2026-12-02", "classification": "EXPENSE", "legacyType": "debit", "merchant": "Cab", "categoryId": "%s", "accountId": "%s", "amountPaise": 12000, "description": "Archived cat" },
                    { "id": "33000000-0000-0000-0000-000000000103", "txDate": "2026-12-03", "classification": "TRANSFER", "legacyType": "debit", "merchant": "ATM", "fromAccountId": "%s", "toAccountId": "%s", "amountPaise": 20000, "description": "Move" },
                    { "id": "33000000-0000-0000-0000-000000000104", "txDate": "2026-12-04", "classification": "LOAN_RECEIVED", "legacyType": "credit", "merchant": "Friend", "accountId": "%s", "amountPaise": 30000, "description": "Loan" }
                  ],
                  "budgets": [
                    { "id": "34000000-0000-0000-0000-000000000101", "month": "2026-12", "categoryId": "%s", "limitPaise": 50000, "spentPaise": 99999999 }
                  ]
                }
                """.formatted(
                acc1, acc2, customCat, BUILTIN_SALARY,
                BUILTIN_SALARY, acc1,
                customCat, acc1,
                acc1, acc2,
                acc2,
                BUILTIN_GROCERIES
        );
    }
}
