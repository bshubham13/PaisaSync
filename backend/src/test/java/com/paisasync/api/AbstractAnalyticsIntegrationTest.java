package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.common.config.CurrentUserProvider;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
abstract class AbstractAnalyticsIntegrationTest {

    private static final String BUILT_IN_EXPENSE_FOOD_ID = "10000000-0000-0000-0000-000000000004";
    private static final String BUILT_IN_INCOME_SALARY_ID = "20000000-0000-0000-0000-000000000001";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void cleanNonSeedTestData() {
        String dbName = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        assertThat(dbName).isNotEqualToIgnoringCase("paisasync");

        jdbcTemplate.update("DELETE FROM budgets");
        jdbcTemplate.update("DELETE FROM transactions");
        jdbcTemplate.update("DELETE FROM accounts");
        jdbcTemplate.update("DELETE FROM categories WHERE is_built_in = FALSE");
        jdbcTemplate.update(
                "DELETE FROM users WHERE id <> UUID_TO_BIN(?)",
                CurrentUserProvider.DEV_USER_ID.toString()
        );
    }

    @Test
    void emptyDatasetReturnsZeroTotalsNullRatesAndEmptyLists() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/months"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/analytics/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incomePaise").value(0))
                .andExpect(jsonPath("$.expensesPaise").value(0))
                .andExpect(jsonPath("$.savingsPaise").value(0))
                .andExpect(jsonPath("$.savingsRate").doesNotExist())
                .andExpect(jsonPath("$.transactionCount").value(0));

        mockMvc.perform(get("/api/v1/analytics/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/analytics/monthly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/analytics/trend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(0));

        mockMvc.perform(get("/api/v1/analytics/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topCategory").doesNotExist())
                .andExpect(jsonPath("$.largestExpense").doesNotExist())
                .andExpect(jsonPath("$.averageDailySpendPaise").value(0))
                .andExpect(jsonPath("$.activeSpendingDays").value(0))
                .andExpect(jsonPath("$.monthOverMonth").doesNotExist());
    }

    @Test
    void analyticsExcludesTransfersAndLoansAnchorsToLatestMonthSupportsArchivedAndIsolatesUsers() throws Exception {
        String bankId = createAccount("Analytics Bank", "bank", 0L);
        String cashId = createAccount("Analytics Cash", "cash", 0L);

        // Create custom category and archive it after adding a historical expense
        MvcResult customCatRes = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Legacy Hobby","type":"expense"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String archivedCatId = readId(customCatRes);

        // 4-month historical dataset anchored in 2025 (not current system month)
        createTx("INCOME", 100_000L, "Sep Salary", "2025-09-01", BUILT_IN_INCOME_SALARY_ID, bankId, null, null);
        createTx("EXPENSE", 20_000L, "Sep Food", "2025-09-10", BUILT_IN_EXPENSE_FOOD_ID, bankId, null, null);

        createTx("INCOME", 100_000L, "Oct Salary", "2025-10-01", BUILT_IN_INCOME_SALARY_ID, bankId, null, null);
        createTx("EXPENSE", 30_000L, "Oct Food", "2025-10-12", BUILT_IN_EXPENSE_FOOD_ID, bankId, null, null);

        createTx("EXPENSE", 40_000L, "Nov Food", "2025-11-15", BUILT_IN_EXPENSE_FOOD_ID, bankId, null, null);

        createTx("INCOME", 200_000L, "Dec Salary", "2025-12-01", BUILT_IN_INCOME_SALARY_ID, bankId, null, null);
        createTx("EXPENSE", 60_000L, "Dec Hobby", "2025-12-05", archivedCatId, bankId, null, null);

        // TRANSFER and LOAN_RECEIVED must be excluded from all analytics totals/counts/insights
        createTx("TRANSFER", 50_000L, null, "2025-12-06", null, null, bankId, cashId);
        createTx("LOAN_RECEIVED", 99_000L, "Uncle", "2025-12-07", null, cashId, null, null);

        // Archive custom category -> name must still resolve in historical analytics
        mockMvc.perform(post("/api/v1/categories/{id}/archive", archivedCatId))
                .andExpect(status().isOk());

        // Foreign user transactions must never leak
        UUID otherUserId = UUID.randomUUID();
        UUID otherAccId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'an-other@paisasync.local', 'Other')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO accounts (id, user_id, name, name_normalized, type, opening_balance_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Other Bank', 'other bank', 'bank', 0)",
                otherAccId.toString(), otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, category_id, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'INCOME', 'credit', 999999, 'Foreign', '2025-12-20', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                UUID.randomUUID().toString(), otherUserId.toString(), BUILT_IN_INCOME_SALARY_ID, otherAccId.toString()
        );

        // /months
        mockMvc.perform(get("/api/v1/analytics/months"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0]").value("2025-09"))
                .andExpect(jsonPath("$[3]").value("2025-12"));

        // /overview?timeframe=all -> INCOME=400000, EXPENSE=150000, count=7 (excludes TRANSFER, LOAN_RECEIVED, foreign)
        mockMvc.perform(get("/api/v1/analytics/overview").param("timeframe", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incomePaise").value(400_000))
                .andExpect(jsonPath("$.expensesPaise").value(150_000))
                .andExpect(jsonPath("$.savingsPaise").value(250_000))
                .andExpect(jsonPath("$.savingsRate").value(62.5))
                .andExpect(jsonPath("$.transactionCount").value(7));

        // /overview?timeframe=3m -> anchored to 2025-12 -> includes 2025-10, 2025-11, 2025-12 only
        mockMvc.perform(get("/api/v1/analytics/overview").param("timeframe", "3m"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incomePaise").value(300_000))
                .andExpect(jsonPath("$.expensesPaise").value(130_000))
                .andExpect(jsonPath("$.transactionCount").value(5));

        // /categories?timeframe=2025-12 -> includes archived category name
        mockMvc.perform(get("/api/v1/analytics/categories").param("timeframe", "2025-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].categoryName").value("Legacy Hobby"))
                .andExpect(jsonPath("$[0].amountPaise").value(60_000))
                .andExpect(jsonPath("$[0].percent").value(100.0));

        // /trend granularity switching: all (4 months) -> monthly, 3m -> daily, 2025-12 -> daily
        mockMvc.perform(get("/api/v1/analytics/trend").param("timeframe", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granularity").value("monthly"))
                .andExpect(jsonPath("$.points.length()").value(4));

        mockMvc.perform(get("/api/v1/analytics/trend").param("timeframe", "3m"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granularity").value("daily"))
                .andExpect(jsonPath("$.points.length()").value(3));

        // /insights?timeframe=all -> MoM compares 2025-12 (60000) vs 2025-11 (40000) => +20000 (+50%)
        mockMvc.perform(get("/api/v1/analytics/insights").param("timeframe", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topCategory.categoryName").value("Food & Dining"))
                .andExpect(jsonPath("$.largestExpense.merchant").value("Dec Hobby"))
                .andExpect(jsonPath("$.largestExpense.categoryName").value("Legacy Hobby"))
                .andExpect(jsonPath("$.activeSpendingDays").value(4))
                .andExpect(jsonPath("$.monthOverMonth.deltaAmountPaise").value(20_000))
                .andExpect(jsonPath("$.monthOverMonth.deltaPercent").value(50.0));
    }

    private String createAccount(String name, String type, long openingBalancePaise) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","type":"%s","openingBalancePaise":%d}
                                """.formatted(name, type, openingBalancePaise)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private void createTx(
            String classification,
            long amountPaise,
            String merchant,
            String txDate,
            String categoryId,
            String accountId,
            String fromAccountId,
            String toAccountId
    ) throws Exception {
        String body = """
                {
                  "classification": "%s",
                  "amountPaise": %d,
                  "merchant": %s,
                  "txDate": "%s",
                  "categoryId": %s,
                  "accountId": %s,
                  "fromAccountId": %s,
                  "toAccountId": %s
                }
                """.formatted(
                classification,
                amountPaise,
                merchant == null ? "null" : "\"" + merchant + "\"",
                txDate,
                categoryId == null ? "null" : "\"" + categoryId + "\"",
                accountId == null ? "null" : "\"" + accountId + "\"",
                fromAccountId == null ? "null" : "\"" + fromAccountId + "\"",
                toAccountId == null ? "null" : "\"" + toAccountId + "\""
        );
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("id").asText();
    }
}
