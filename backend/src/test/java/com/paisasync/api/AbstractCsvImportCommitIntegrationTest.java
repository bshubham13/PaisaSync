package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.account.AccountRequest;
import com.paisasync.api.account.AccountResponse;
import com.paisasync.api.account.AccountService;
import com.paisasync.api.account.AccountType;
import com.paisasync.api.csv.CsvColumnMapping.AmountMode;
import com.paisasync.api.restore.dto.CsvImportCommitRequest;
import com.paisasync.api.restore.dto.CsvImportCommitRequest.CsvRowOverride;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest.ColumnMappingDto;
import com.paisasync.api.restore.dto.CsvImportProfile;
import com.paisasync.api.restore.dto.CsvRowAction;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import com.paisasync.api.transaction.TransactionRequest;
import com.paisasync.api.transaction.TransactionService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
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
abstract class AbstractCsvImportCommitIntegrationTest {

    private static final UUID BUILTIN_FOOD = UUID.fromString("10000000-0000-0000-0000-000000000004");

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected AccountService accountService;

    @Autowired
    protected TransactionService transactionService;

    @Autowired
    protected TransactionRepository transactionRepository;

    @BeforeEach
    void cleanNonSeedTestData() {
        TestDatabaseGuard.assertIsolatedTestDatabase(jdbcTemplate);
        TestDatabaseGuard.cleanImportTablesIfPresent(jdbcTemplate);

        jdbcTemplate.update("DELETE FROM budgets");
        jdbcTemplate.update("DELETE FROM transactions");
        jdbcTemplate.update("DELETE FROM accounts");
        jdbcTemplate.update("DELETE FROM categories WHERE is_built_in = FALSE");
    }

    @Test
    void commitsAllClassificationsIdenticalRowsExplicitSkipsReimportAndTokenRetry() throws Exception {
        AccountResponse hdfc = accountService.createAccount(new AccountRequest("HDFC Bank", AccountType.bank, 100_000L));
        AccountResponse wallet = accountService.createAccount(new AccountRequest("Wallet", AccountType.wallet, 10_000L));

        // Pre-existing transaction for cross-file POSSIBLE_DUPLICATE
        transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.EXPENSE, null, 9900L, "Existing Coffee",
                LocalDate.of(2026, 12, 10), BUILTIN_FOOD, hdfc.id(), null, null, "Manual"
        ));

        String csv = """
                Date,Narration,Debit,Credit
                10/12/2026,Cafe Coffee,99.00,
                11/12/2026,UPI/DR/111/SWIGGY/HDFC,150.00,
                11/12/2026,UPI/DR/111/SWIGGY/HDFC,150.00,
                12/12/2026,Employer Salary,,45000.00
                13/12/2026,ATM/TFR TO WALLET,500.00,
                14/12/2026,TFR FROM WALLET,,200.00
                15/12/2026,Friend Loan,,1000.00
                31/02/2026,Bad Date Row,50.00,
                """;

        MockMultipartFile file = csvFile("stmt.csv", csv);
        String token = previewAndGetToken(file, hdfc.id());

        // Row numbers: header=1, data rows=2..9
        List<CsvRowOverride> overrides = List.of(
                // Row 2 (POSSIBLE_DUPLICATE) -> explicit SKIP
                new CsvRowOverride(2, CsvRowAction.SKIP, null, null, null, null, null),
                // Row 6 (debit TRANSFER): from=hdfc, to=wallet
                new CsvRowOverride(6, CsvRowAction.IMPORT, TransactionClassification.TRANSFER,
                        null, wallet.id(), "Wallet Topup", null),
                // Row 7 (credit TRANSFER): from=wallet, to=hdfc
                new CsvRowOverride(7, CsvRowAction.IMPORT, TransactionClassification.TRANSFER,
                        null, wallet.id(), "Wallet Sweep", null),
                // Row 8 (LOAN_RECEIVED): credit only, categoryId=null
                new CsvRowOverride(8, CsvRowAction.IMPORT, TransactionClassification.LOAN_RECEIVED,
                        null, null, "Friend Loan", null),
                // Row 9 (INVALID) -> explicit SKIP
                new CsvRowOverride(9, CsvRowAction.SKIP, null, null, null, null, null)
        );

        MvcResult commitRes = mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(file)
                        .file(commitRequestPart(token, hdfc.id(), overrides)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(false))
                .andExpect(jsonPath("$.createdCount").value(6))
                .andExpect(jsonPath("$.skippedCount").value(2))
                .andExpect(jsonPath("$.createdByClassification.expense").value(2))
                .andExpect(jsonPath("$.createdByClassification.income").value(1))
                .andExpect(jsonPath("$.createdByClassification.transfer").value(2))
                .andExpect(jsonPath("$.createdByClassification.loanReceived").value(1))
                .andReturn();

        JsonNode commitBody = objectMapper.readTree(commitRes.getResponse().getContentAsString());
        String batchId = commitBody.get("batchId").asText();

        assertThat(countRows("transactions")).isEqualTo(7); // 1 seeded + 6 created
        assertThat(countRows("imported_row_fingerprints")).isEqualTo(6);

        // Verify debit/credit TRANSFER direction and LOAN_RECEIVED categoryId=null
        List<TransactionEntity> allTx = transactionRepository.findAllByUserIdOrderByIdAsc(
                UUID.fromString("00000000-0000-0000-0000-000000000001"));
        TransactionEntity debitTfr = allTx.stream()
                .filter(t -> "Wallet Topup".equals(t.getMerchant())).findFirst().orElseThrow();
        assertThat(debitTfr.getFromAccountId()).isEqualTo(hdfc.id());
        assertThat(debitTfr.getToAccountId()).isEqualTo(wallet.id());
        assertThat(debitTfr.getCategoryId()).isNull();

        TransactionEntity creditTfr = allTx.stream()
                .filter(t -> "Wallet Sweep".equals(t.getMerchant())).findFirst().orElseThrow();
        assertThat(creditTfr.getFromAccountId()).isEqualTo(wallet.id());
        assertThat(creditTfr.getToAccountId()).isEqualTo(hdfc.id());
        assertThat(creditTfr.getCategoryId()).isNull();

        TransactionEntity loanTx = allTx.stream()
                .filter(t -> t.getClassification() == TransactionClassification.LOAN_RECEIVED).findFirst().orElseThrow();
        assertThat(loanTx.getAccountId()).isEqualTo(hdfc.id());
        assertThat(loanTx.getCategoryId()).isNull();

        // Retry with SAME previewToken -> alreadyCommitted=true, no duplicate transactions
        mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(file)
                        .file(commitRequestPart(token, hdfc.id(), overrides)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(true))
                .andExpect(jsonPath("$.batchId").value(batchId))
                .andExpect(jsonPath("$.createdCount").value(6));

        assertThat(countRows("transactions")).isEqualTo(7);

        // Re-preview exact same file -> fileAlreadyImported=true, all 7 valid rows ALREADY_IMPORTED, 1 INVALID
        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(previewRequestPart(hdfc.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileAlreadyImported").value(true))
                .andExpect(jsonPath("$.summary.alreadyImportedCount").value(7))
                .andExpect(jsonPath("$.summary.invalidCount").value(1));
    }

    @Test
    void rollsBackEntireBatchWhenOneSelectedRowFailsAndSupportsNoOpAllSkipAndImportAnyway() throws Exception {
        AccountResponse hdfc = accountService.createAccount(new AccountRequest("HDFC Bank", AccountType.bank, 0L));

        String csv = """
                Date,Narration,Debit,Credit
                19/12/2026,Swiggy,150.00,
                19/12/2026,Zomato,200.00,
                """;
        MockMultipartFile file = csvFile("two.csv", csv);
        String token1 = previewAndGetToken(file, hdfc.id());

        // Row 3 has invalid categoryId -> whole batch must roll back (0 transactions, 0 batches)
        mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(file)
                        .file(commitRequestPart(token1, hdfc.id(), List.of(
                                new CsvRowOverride(3, CsvRowAction.IMPORT, TransactionClassification.EXPENSE,
                                        UUID.randomUUID(), null, null, null)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-category"));

        assertThat(countRows("transactions")).isZero();
        assertThat(countRows("import_batches")).isZero();
        assertThat(countRows("imported_row_fingerprints")).isZero();
        assertThat(countRows("import_preview_tokens")).isZero();

        // All-SKIP no-op batch -> createdCount=0, skippedCount=2
        String token2 = previewAndGetToken(file, hdfc.id());
        List<CsvRowOverride> skipAll = List.of(
                new CsvRowOverride(2, CsvRowAction.SKIP, null, null, null, null, null),
                new CsvRowOverride(3, CsvRowAction.SKIP, null, null, null, null, null));

        mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(file)
                        .file(commitRequestPart(token2, hdfc.id(), skipAll)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(false))
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.skippedCount").value(2));

        // Retry all-SKIP with same token -> alreadyCommitted=true, createdCount=0
        mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(file)
                        .file(commitRequestPart(token2, hdfc.id(), skipAll)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyCommitted").value(true))
                .andExpect(jsonPath("$.createdCount").value(0));

        // Fresh preview of same file after all-SKIP -> still READY (not blocked!)
        String token3 = previewAndGetToken(file, hdfc.id());
        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(previewRequestPart(hdfc.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileAlreadyImported").value(false))
                .andExpect(jsonPath("$.summary.readyCount").value(2));

        // Commit now -> createdCount=2
        mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(file)
                        .file(commitRequestPart(token3, hdfc.id(), List.of())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(2));

        // Different file with identical row -> POSSIBLE_DUPLICATE -> IMPORT_ANYWAY creates 3rd tx cleanly
        MockMultipartFile fileB = csvFile("other.csv", "Date,Narration,Debit,Credit\n19/12/2026,Swiggy,150.00,\n");
        String tokenB = previewAndGetToken(fileB, hdfc.id());
        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(fileB)
                        .file(previewRequestPart(hdfc.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.possibleDuplicateCount").value(1));

        mockMvc.perform(multipart("/api/v1/import/csv/commit")
                        .file(fileB)
                        .file(commitRequestPart(tokenB, hdfc.id(), List.of(
                                new CsvRowOverride(2, CsvRowAction.IMPORT_ANYWAY, null, null, null, null, null)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1));

        assertThat(countRows("transactions")).isEqualTo(3);
    }

    @Test
    void concurrentCommitAttemptsWithDistinctTokensPreventDuplicates() throws Exception {
        AccountResponse hdfc = accountService.createAccount(new AccountRequest("HDFC Bank", AccountType.bank, 0L));
        MockMultipartFile file = csvFile("race.csv", "Date,Narration,Debit,Credit\n19/12/2026,Swiggy,150.00,\n");

        String tokenA = previewAndGetToken(file, hdfc.id());
        String tokenB = previewAndGetToken(file, hdfc.id());

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> callA = () -> {
                startGate.await();
                return mockMvc.perform(multipart("/api/v1/import/csv/commit")
                                .file(file)
                                .file(commitRequestPart(tokenA, hdfc.id(), List.of())))
                        .andReturn().getResponse().getStatus();
            };
            Callable<Integer> callB = () -> {
                startGate.await();
                return mockMvc.perform(multipart("/api/v1/import/csv/commit")
                                .file(file)
                                .file(commitRequestPart(tokenB, hdfc.id(), List.of())))
                        .andReturn().getResponse().getStatus();
            };

            Future<Integer> fA = pool.submit(callA);
            Future<Integer> fB = pool.submit(callB);
            startGate.countDown();

            int statusA = fA.get();
            int statusB = fB.get();
            assertThat(List.of(statusA, statusB)).containsExactlyInAnyOrder(200, 409);
            assertThat(countRows("transactions")).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private String previewAndGetToken(MockMultipartFile file, UUID accountId) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(previewRequestPart(accountId)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("previewToken").asText();
    }

    private MockMultipartFile previewRequestPart(UUID accountId) throws Exception {
        CsvImportPreviewRequest req = new CsvImportPreviewRequest(
                accountId,
                CsvImportProfile.GENERIC,
                new ColumnMappingDto(",", "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null)
        );
        return new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(req));
    }

    private MockMultipartFile commitRequestPart(
            String token,
            UUID accountId,
            List<CsvRowOverride> overrides
    ) throws Exception {
        CsvImportCommitRequest req = new CsvImportCommitRequest(
                token,
                accountId,
                CsvImportProfile.GENERIC,
                new ColumnMappingDto(",", "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null),
                overrides
        );
        return new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(req));
    }

    private static MockMultipartFile csvFile(String name, String content) {
        return new MockMultipartFile("file", name, "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private int countRows(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return count != null ? count : 0;
    }
}
