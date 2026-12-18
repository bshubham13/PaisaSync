package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paisasync.api.common.config.CurrentUserProvider;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "paisasync.demo-seed.enabled=true")
abstract class AbstractDemoSeedIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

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
    void seedsIdempotentlyAndPopulatesValidBudgetsAndAnalytics() throws Exception {
        // First run inserts all deterministic demo records
        mockMvc.perform(post("/api/v1/dev/seed-demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.alreadySeeded").value(false))
                .andExpect(jsonPath("$.accountsCreated").value(4))
                .andExpect(jsonPath("$.accountsSkipped").value(0))
                .andExpect(jsonPath("$.transactionsCreated").value(32))
                .andExpect(jsonPath("$.transactionsSkipped").value(0))
                .andExpect(jsonPath("$.budgetsCreated").value(8))
                .andExpect(jsonPath("$.budgetsSkipped").value(0));

        // Second run is a no-op
        mockMvc.perform(post("/api/v1/dev/seed-demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadySeeded").value(true))
                .andExpect(jsonPath("$.accountsCreated").value(0))
                .andExpect(jsonPath("$.accountsSkipped").value(4))
                .andExpect(jsonPath("$.transactionsCreated").value(0))
                .andExpect(jsonPath("$.transactionsSkipped").value(32))
                .andExpect(jsonPath("$.budgetsCreated").value(0))
                .andExpect(jsonPath("$.budgetsSkipped").value(8));

        // Verify seeded budgets for 2026-12 contain on_track, warning, and exceeded states
        mockMvc.perform(get("/api/v1/budgets").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.summary.warningCount").value(2))
                .andExpect(jsonPath("$.summary.exceededCount").value(1));

        // Verify analytics excludes TRANSFER (3) and LOAN_RECEIVED (1) => 32 - 4 = 28 INCOME/EXPENSE rows
        mockMvc.perform(get("/api/v1/analytics/overview").param("timeframe", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionCount").value(28))
                .andExpect(jsonPath("$.incomePaise").value(52_620_000));
    }

    @Test
    void naturalAccountNameCollisionSkipsAccountAndDependentTransactions() throws Exception {
        // Pre-create user account named "HDFC Salary" with a different UUID
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"HDFC Salary","type":"bank","openingBalancePaise":99999}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/dev/seed-demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountsCreated").value(3))
                .andExpect(jsonPath("$.accountsSkipped").value(1));

        // Existing user's "HDFC Salary" must remain completely untouched
        mockMvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'HDFC Salary')].balancePaise").value(99_999))
                .andExpect(jsonPath("$[?(@.name == 'HDFC Salary')].transactionCount").value(0));
    }

    @Test
    void deterministicUuidCollisionWithForeignUserSkipsAccountAndDependentTransactions() throws Exception {
        UUID otherUserId = UUID.randomUUID();
        String demoCashUuid = "30000000-0000-0000-0000-000000000004";

        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'seed-other@paisasync.local', 'Other')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO accounts (id, user_id, name, name_normalized, type, opening_balance_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Foreign Cash', 'foreign cash', 'cash', 12345)",
                demoCashUuid, otherUserId.toString()
        );

        mockMvc.perform(post("/api/v1/dev/seed-demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountsCreated").value(3))
                .andExpect(jsonPath("$.accountsSkipped").value(1));

        // Confirm zero transactions were attached to the foreign colliding account UUID
        Integer txOnForeign = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE account_id = UUID_TO_BIN(?) OR from_account_id = UUID_TO_BIN(?) OR to_account_id = UUID_TO_BIN(?)",
                Integer.class,
                demoCashUuid, demoCashUuid, demoCashUuid
        );
        assertThat(txOnForeign).isZero();
    }
}
