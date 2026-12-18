package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
abstract class AbstractBudgetIntegrationTest {

    private static final String BUILT_IN_EXPENSE_FOOD_ID = "10000000-0000-0000-0000-000000000004";
    private static final String BUILT_IN_EXPENSE_GROCERIES_ID = "10000000-0000-0000-0000-000000000006";
    private static final String BUILT_IN_EXPENSE_TRAVEL_ID = "10000000-0000-0000-0000-000000000014";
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
    void budgetCrudThresholdsExpenseOnlySpendingAndDuplicateGuard() throws Exception {
        String bankId = createAccount("Budget Bank", "bank", 500_000L);
        String cashId = createAccount("Budget Cash", "cash", 50_000L);

        // Create 3 budgets in 2026-12: Food (80% -> warning), Groceries (100% -> warning), Travel (>100% -> exceeded)
        String foodBudgetId = createBudget("2026-12", BUILT_IN_EXPENSE_FOOD_ID, 100_000L);
        createBudget("2026-12", BUILT_IN_EXPENSE_GROCERIES_ID, 50_000L);
        createBudget("2026-12", BUILT_IN_EXPENSE_TRAVEL_ID, 20_000L);

        // Duplicate (month, category) -> 409
        mockMvc.perform(post("/api/v1/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":90000}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("budget-already-exists"));

        // Income category rejected -> 400
        mockMvc.perform(post("/api/v1/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":10000}
                                """.formatted(BUILT_IN_INCOME_SALARY_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("category-type-mismatch"));

        // EXPENSE transactions in 2026-12
        createTx("EXPENSE", 80_000L, "Resto", "2026-12-05", BUILT_IN_EXPENSE_FOOD_ID, bankId, null, null);
        createTx("EXPENSE", 50_000L, "Mart", "2026-12-06", BUILT_IN_EXPENSE_GROCERIES_ID, bankId, null, null);
        createTx("EXPENSE", 25_000L, "Flight", "2026-12-07", BUILT_IN_EXPENSE_TRAVEL_ID, bankId, null, null);

        // Non-EXPENSE and other-month transactions must NOT affect 2026-12 budget progress
        createTx("INCOME", 200_000L, "Salary", "2026-12-01", BUILT_IN_INCOME_SALARY_ID, bankId, null, null);
        createTx("TRANSFER", 30_000L, null, "2026-12-02", null, null, bankId, cashId);
        createTx("LOAN_RECEIVED", 40_000L, "Friend", "2026-12-03", null, cashId, null, null);
        createTx("EXPENSE", 99_000L, "Nov Food", "2026-11-28", BUILT_IN_EXPENSE_FOOD_ID, bankId, null, null);

        // Verify list + summary
        mockMvc.perform(get("/api/v1/budgets").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.summary.totalLimitPaise").value(170_000))
                .andExpect(jsonPath("$.summary.totalSpentPaise").value(155_000))
                .andExpect(jsonPath("$.summary.totalRemainingPaise").value(15_000))
                .andExpect(jsonPath("$.summary.warningCount").value(2))
                .andExpect(jsonPath("$.summary.exceededCount").value(1));

        // Verify Food is 80% warning, then raise limit to 120_000 -> on_track
        mockMvc.perform(get("/api/v1/budgets/{id}", foodBudgetId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spentPaise").value(80_000))
                .andExpect(jsonPath("$.status").value("warning"))
                .andExpect(jsonPath("$.transactionCount").value(1));

        mockMvc.perform(put("/api/v1/budgets/{id}", foodBudgetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":120000}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("on_track"))
                .andExpect(jsonPath("$.remainingPaise").value(40_000));

        mockMvc.perform(delete("/api/v1/budgets/{id}", foodBudgetId))
                .andExpect(status().isNoContent());
    }

    @Test
    void archivedCategoryOwnershipAndCategoryDeleteProtection() throws Exception {
        MvcResult customCatRes = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pets","type":"expense"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String customCatId = readId(customCatRes);

        String budgetId = createBudget("2026-12", customCatId, 20_000L);

        // Category is protected from deletion while referenced by budget
        mockMvc.perform(delete("/api/v1/categories/{id}", customCatId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-in-use"));

        // Archive custom category -> new budget rejected, existing budget editable when preserving categoryId
        mockMvc.perform(post("/api/v1/categories/{id}/archive", customCatId))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2027-01","categoryId":"%s","limitPaise":20000}
                                """.formatted(customCatId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-archived"));

        mockMvc.perform(put("/api/v1/budgets/{id}", budgetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":25000}
                                """.formatted(customCatId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limitPaise").value(25_000));

        // Delete budget -> custom category can now be deleted
        mockMvc.perform(delete("/api/v1/budgets/{id}", budgetId))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/categories/{id}", customCatId))
                .andExpect(status().isNoContent());

        // Foreign user budget isolation (404 on GET, PUT, DELETE)
        UUID otherUserId = UUID.randomUUID();
        UUID otherBudgetId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'b-other@paisasync.local', 'Other')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO budgets (id, user_id, month_key, category_id, limit_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), '2026-12', UUID_TO_BIN(?), 50000)",
                otherBudgetId.toString(), otherUserId.toString(), BUILT_IN_EXPENSE_FOOD_ID
        );

        mockMvc.perform(get("/api/v1/budgets/{id}", otherBudgetId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("budget-not-found"));

        mockMvc.perform(put("/api/v1/budgets/{id}", otherBudgetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":1000}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("budget-not-found"));

        mockMvc.perform(delete("/api/v1/budgets/{id}", otherBudgetId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("budget-not-found"));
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

    private String createBudget(String month, String categoryId, long limitPaise) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"%s","categoryId":"%s","limitPaise":%d}
                                """.formatted(month, categoryId, limitPaise)))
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
