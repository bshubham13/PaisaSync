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
import com.paisasync.api.restore.ImportBatchEntity;
import com.paisasync.api.restore.ImportBatchRepository;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest.ColumnMappingDto;
import com.paisasync.api.restore.dto.CsvImportProfile;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionRequest;
import com.paisasync.api.transaction.TransactionService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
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
abstract class AbstractCsvImportPreviewIntegrationTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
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
    protected ImportBatchRepository importBatchRepository;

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
    void previewPerformsZeroDbWritesAndHandlesDuplicatesIdenticalRowsAndNoOpBatches() throws Exception {
        AccountResponse hdfc = accountService.createAccount(new AccountRequest("HDFC Bank", AccountType.bank, 100_000L));
        AccountResponse icici = accountService.createAccount(new AccountRequest("ICICI Bank", AccountType.bank, 50_000L));

        // Seed 1 existing transaction for partial-overlap / cross-file duplicate test
        transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.EXPENSE,
                null,
                15000L,
                "Swiggy",
                LocalDate.of(2026, 12, 15),
                BUILTIN_FOOD,
                hdfc.id(),
                null,
                null,
                "Manual coffee/food"
        ));

        String csv = """
                Account Statement
                Date,Narration,Debit,Credit
                ,Opening Balance,,1000.00
                15/12/2026,UPI/DR/111/SWIGGY/HDFC,150.00,
                16/12/2026,UPI/DR/222/ZOMATO/HDFC,250.00,
                16/12/2026,UPI/DR/222/ZOMATO/HDFC,250.00,
                31/02/2026,Bad Date,100.00,
                """;

        MockMultipartFile file = new MockMultipartFile(
                "file", "hdfc.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile reqPart = requestPart(hdfc.id());

        MvcResult res = mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(reqPart))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previewToken").isNotEmpty())
                .andExpect(jsonPath("$.workspaceFingerprint").isNotEmpty())
                .andExpect(jsonPath("$.fileAlreadyImported").value(false))
                .andExpect(jsonPath("$.summary.totalDataRows").value(4))
                .andExpect(jsonPath("$.summary.ignoredSummaryRows").value(2))
                .andExpect(jsonPath("$.summary.possibleDuplicateCount").value(1))
                .andExpect(jsonPath("$.summary.readyCount").value(2))
                .andExpect(jsonPath("$.summary.invalidCount").value(1))
                .andExpect(jsonPath("$.summary.canCommitDirectly").value(false))
                .andExpect(jsonPath("$.rows[0].status").value("POSSIBLE_DUPLICATE"))
                .andExpect(jsonPath("$.rows[1].status").value("READY"))
                .andExpect(jsonPath("$.rows[2].status").value("READY"))
                .andExpect(jsonPath("$.rows[3].status").value("INVALID"))
                .andReturn();

        // Zero DB writes during preview
        assertThat(countRows("transactions")).isEqualTo(1);
        assertThat(countRows("import_batches")).isZero();
        assertThat(countRows("import_preview_tokens")).isZero();
        assertThat(countRows("imported_row_fingerprints")).isZero();

        JsonNode body = objectMapper.readTree(res.getResponse().getContentAsString());
        String fileSha = body.get("fileSha256").asText();

        // A no-op batch (createdCount = 0) must NOT mark fileAlreadyImported = true
        importBatchRepository.save(new ImportBatchEntity(
                UUID.randomUUID(), USER_ID, "CSV_IMPORT", hdfc.id(), fileSha, "ws", "COMMITTED", 0, 4, 0));

        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(requestPart(hdfc.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileAlreadyImported").value(false));

        // A committed batch with createdCount > 0 marks same file + same account ALREADY_IMPORTED,
        // while same file + different account remains READY
        importBatchRepository.save(new ImportBatchEntity(
                UUID.randomUUID(), USER_ID, "CSV_IMPORT", hdfc.id(), fileSha, "ws", "COMMITTED", 2, 2, 0));

        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(requestPart(hdfc.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileAlreadyImported").value(true))
                .andExpect(jsonPath("$.summary.alreadyImportedCount").value(3));

        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(requestPart(icici.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileAlreadyImported").value(false))
                .andExpect(jsonPath("$.summary.readyCount").value(3));
    }

    @Test
    void rejectsUnknownAccountAndMalformedCsv() throws Exception {
        AccountResponse hdfc = accountService.createAccount(new AccountRequest("HDFC Bank", AccountType.bank, 0L));

        MockMultipartFile file = new MockMultipartFile(
                "file", "bad.csv", "text/csv",
                "Date,Narration,Debit,Credit\n19/12/2026,\"Unclosed,100,".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(requestPart(UUID.randomUUID())))
                .andExpect(status().isNotFound());

        mockMvc.perform(multipart("/api/v1/import/csv/preview")
                        .file(file)
                        .file(requestPart(hdfc.id())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("malformed-csv"));
    }

    private MockMultipartFile requestPart(UUID accountId) throws Exception {
        CsvImportPreviewRequest req = new CsvImportPreviewRequest(
                accountId,
                CsvImportProfile.GENERIC,
                new ColumnMappingDto(",", "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null)
        );
        return new MockMultipartFile(
                "request",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(req)
        );
    }

    private int countRows(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return count != null ? count : 0;
    }
}
