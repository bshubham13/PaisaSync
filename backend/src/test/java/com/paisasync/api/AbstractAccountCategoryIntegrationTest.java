package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
abstract class AbstractAccountCategoryIntegrationTest {

    private static final String BUILT_IN_EXPENSE_FOOD_ID = "10000000-0000-0000-0000-000000000004";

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
    void accountsCrudDuplicateGuardOwnershipAndDerivedBalances() throws Exception {
        // Create two accounts
        MvcResult hdfcResult = mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"  HDFC Bank  ","type":"bank","openingBalancePaise":100000}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("HDFC Bank"))
                .andExpect(jsonPath("$.balancePaise").value(100000))
                .andExpect(jsonPath("$.transactionCount").value(0))
                .andReturn();

        String hdfcId = readId(hdfcResult);

        MvcResult cashResult = mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Cash Wallet","type":"cash","openingBalancePaise":20000}
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String cashId = readId(cashResult);

        // Duplicate normalized name rejected with 409
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"hdfc bank","type":"savings","openingBalancePaise":0}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("account-already-exists"));

        // Update account
        mockMvc.perform(put("/api/v1/accounts/{id}", cashId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pocket Cash","type":"wallet","openingBalancePaise":25000}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pocket Cash"))
                .andExpect(jsonPath("$.type").value("wallet"))
                .andExpect(jsonPath("$.openingBalancePaise").value(25000));

        // Seed transactions to verify ledger balance derivation:
        // HDFC: +100000 opening + 50000 (INCOME) - 12000 (EXPENSE) - 15000 (TRANSFER out) = 123000, txCount=3
        // Cash: +25000 opening + 15000 (TRANSFER in) + 5000 (LOAN_RECEIVED) = 45000, txCount=2
        String devUser = CurrentUserProvider.DEV_USER_ID.toString();
        String salaryCat = "20000000-0000-0000-0000-000000000001";

        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, category_id, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'INCOME', 'credit', 50000, 'Acme', '2026-12-01', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                UUID.randomUUID().toString(), devUser, salaryCat, hdfcId
        );
        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, category_id, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'EXPENSE', 'debit', 12000, 'Cafe', '2026-12-02', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                UUID.randomUUID().toString(), devUser, BUILT_IN_EXPENSE_FOOD_ID, hdfcId
        );
        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, from_account_id, to_account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'TRANSFER', 'debit', 15000, 'ATM', '2026-12-03', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                UUID.randomUUID().toString(), devUser, hdfcId, cashId
        );
        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'LOAN_RECEIVED', 'credit', 5000, 'Friend', '2026-12-04', UUID_TO_BIN(?))",
                UUID.randomUUID().toString(), devUser, cashId
        );

        mockMvc.perform(get("/api/v1/accounts/{id}", hdfcId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise").value(123000))
                .andExpect(jsonPath("$.transactionCount").value(3));

        mockMvc.perform(get("/api/v1/accounts/{id}", cashId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise").value(45000))
                .andExpect(jsonPath("$.transactionCount").value(2));

        // Account with linked transactions cannot be deleted
        mockMvc.perform(delete("/api/v1/accounts/{id}", hdfcId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("account-in-use"));

        // Unused account can be deleted
        MvcResult unusedResult = mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Temp Account","type":"savings","openingBalancePaise":0}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String unusedId = readId(unusedResult);

        mockMvc.perform(delete("/api/v1/accounts/{id}", unusedId))
                .andExpect(status().isNoContent());

        // Foreign user's account returns 404
        UUID otherUserId = UUID.randomUUID();
        UUID otherAccountId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'other@paisasync.local', 'Other')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO accounts (id, user_id, name, name_normalized, type, opening_balance_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Other Bank', 'other bank', 'bank', 1000)",
                otherAccountId.toString(), otherUserId.toString()
        );

        mockMvc.perform(get("/api/v1/accounts/{id}", otherAccountId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(put("/api/v1/accounts/{id}", otherAccountId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Hijacked","type":"bank","openingBalancePaise":0}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(delete("/api/v1/accounts/{id}", otherAccountId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));
    }

    @Test
    void categoriesLifecycleArchivedVisibilityBuiltInProtectionAndInUseGuard() throws Exception {
        // Default list returns 31 built-in categories
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(31));

        // Built-in categories are globally shared and accessible by ID
        mockMvc.perform(get("/api/v1/categories/{id}", BUILT_IN_EXPENSE_FOOD_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBuiltIn").value(true))
                .andExpect(jsonPath("$.code").value("food_dining"));

        mockMvc.perform(get("/api/v1/categories").param("type", "expense"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(18));

        mockMvc.perform(get("/api/v1/categories").param("type", "income"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(13));

        // Built-in categories are immutable
        mockMvc.perform(patch("/api/v1/categories/{id}", BUILT_IN_EXPENSE_FOOD_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Dining"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built-in-category-immutable"));

        mockMvc.perform(post("/api/v1/categories/{id}/archive", BUILT_IN_EXPENSE_FOOD_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built-in-category-immutable"));

        mockMvc.perform(delete("/api/v1/categories/{id}", BUILT_IN_EXPENSE_FOOD_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built-in-category-immutable"));

        // Custom category cannot shadow built-in name for same type
        mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"food & dining","type":"expense"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-already-exists"));

        // Invalid styling rejected
        mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pets","type":"expense","iconKey":"invalid_icon"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-category-icon"));

        // Create custom category with approved styling
        MvcResult createdResult = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pet Care","type":"expense","iconKey":"heart_pulse","accentClass":"bg-chart-coral/10 text-chart-coral"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isBuiltIn").value(false))
                .andExpect(jsonPath("$.isArchived").value(false))
                .andExpect(jsonPath("$.iconKey").value("heart_pulse"))
                .andExpect(jsonPath("$.accentClass").value("bg-chart-coral/10 text-chart-coral"))
                .andReturn();
        String customId = readId(createdResult);

        // Rename custom category
        mockMvc.perform(patch("/api/v1/categories/{id}", customId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pet Supplies"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pet Supplies"));

        // Archive custom category -> hidden by default, visible with includeArchived=true and by ID
        mockMvc.perform(post("/api/v1/categories/{id}/archive", customId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isArchived").value(true));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(31));

        mockMvc.perform(get("/api/v1/categories").param("includeArchived", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(32));

        mockMvc.perform(get("/api/v1/categories/{id}", customId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isArchived").value(true))
                .andExpect(jsonPath("$.name").value("Pet Supplies"));

        // Restore custom category
        mockMvc.perform(post("/api/v1/categories/{id}/restore", customId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isArchived").value(false));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(32));

        // Link a budget to mark category inUse -> DELETE returns 409
        jdbcTemplate.update(
                "INSERT INTO budgets (id, user_id, month_key, category_id, limit_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), '2026-12', UUID_TO_BIN(?), 50000)",
                UUID.randomUUID().toString(), CurrentUserProvider.DEV_USER_ID.toString(), customId
        );

        mockMvc.perform(get("/api/v1/categories/{id}", customId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inUse").value(true));

        mockMvc.perform(delete("/api/v1/categories/{id}", customId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-in-use"));

        // Unused custom category can be deleted
        MvcResult unusedCat = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Side Hustle","type":"income"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value("circle_dollar"))
                .andExpect(jsonPath("$.accentClass").value("bg-pos/10 text-pos"))
                .andReturn();

        mockMvc.perform(delete("/api/v1/categories/{id}", readId(unusedCat)))
                .andExpect(status().isNoContent());

        // Custom category referenced by a transaction cannot be deleted and remains in DB
        MvcResult txAccountResult = mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Tx Guard Bank","type":"bank","openingBalancePaise":10000}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String txAccountId = readId(txAccountResult);

        MvcResult txCatResult = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Books","type":"expense"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String txCatId = readId(txCatResult);

        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, category_id, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'EXPENSE', 'debit', 5000, 'Bookstore', '2026-12-05', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                UUID.randomUUID().toString(),
                CurrentUserProvider.DEV_USER_ID.toString(),
                txCatId,
                txAccountId
        );

        mockMvc.perform(get("/api/v1/categories/{id}", txCatId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inUse").value(true));

        mockMvc.perform(delete("/api/v1/categories/{id}", txCatId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-in-use"));

        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE id = UUID_TO_BIN(?)",
                Integer.class,
                txCatId
        );
        assertThat(remaining).isEqualTo(1);

        // Foreign user's custom category returns 404 on GET, PATCH, archive, restore, DELETE
        UUID otherUserId = UUID.randomUUID();
        UUID otherCategoryId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'cat-other@paisasync.local', 'Other Cat User')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO categories (id, user_id, code, name, name_normalized, type, is_built_in, is_archived, icon_key, accent_class) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), NULL, 'Secret Cat', 'secret cat', 'expense', FALSE, FALSE, 'banknote', 'bg-accent/10 text-accent')",
                otherCategoryId.toString(),
                otherUserId.toString()
        );

        mockMvc.perform(get("/api/v1/categories/{id}", otherCategoryId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));

        mockMvc.perform(patch("/api/v1/categories/{id}", otherCategoryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Hijacked Cat"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));

        mockMvc.perform(post("/api/v1/categories/{id}/archive", otherCategoryId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));

        mockMvc.perform(post("/api/v1/categories/{id}/restore", otherCategoryId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));

        mockMvc.perform(delete("/api/v1/categories/{id}", otherCategoryId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("id").asText();
    }
}
