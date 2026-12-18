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
abstract class AbstractTransactionIntegrationTest {

    private static final String BUILT_IN_EXPENSE_FOOD_ID = "10000000-0000-0000-0000-000000000004";
    private static final String BUILT_IN_EXPENSE_GROCERIES_ID = "10000000-0000-0000-0000-000000000006";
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
    void allClassificationsCrudBalanceRecalculationAndSwitch() throws Exception {
        String bankId = createAccount("HDFC Bank", "bank", 100_000L);
        String cashId = createAccount("Cash", "cash", 20_000L);

        // 1. INCOME (also verifies future date & large paise amount allowed)
        MvcResult incomeRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"INCOME","amountPaise":5000000,"merchant":"Acme Corp","txDate":"2027-01-15","categoryId":"%s","accountId":"%s","description":"Bonus"}
                                """.formatted(BUILT_IN_INCOME_SALARY_ID, bankId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classification").value("INCOME"))
                .andExpect(jsonPath("$.legacyType").value("credit"))
                .andReturn();
        String incomeId = readId(incomeRes);

        // 2. EXPENSE via legacyType only
        MvcResult expenseRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"legacyType":"debit","amountPaise":45000,"merchant":"Zomato","txDate":"2026-12-10","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classification").value("EXPENSE"))
                .andExpect(jsonPath("$.legacyType").value("debit"))
                .andReturn();
        String expenseId = readId(expenseRes);

        // 3. TRANSFER
        MvcResult transferRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":30000,"txDate":"2026-12-11","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(bankId, cashId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classification").value("TRANSFER"))
                .andExpect(jsonPath("$.legacyType").value("debit"))
                .andExpect(jsonPath("$.merchant").value("Transfer: HDFC Bank \u2192 Cash"))
                .andReturn();
        String transferId = readId(transferRes);

        // 4. LOAN_RECEIVED
        MvcResult loanRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"LOAN_RECEIVED","amountPaise":10000,"merchant":"Friend","txDate":"2026-12-12","accountId":"%s"}
                                """.formatted(cashId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classification").value("LOAN_RECEIVED"))
                .andExpect(jsonPath("$.legacyType").value("credit"))
                .andReturn();
        String loanId = readId(loanRes);

        // Check balances:
        // Bank: 100000 + 5000000 - 45000 - 30000 = 5025000, txCount=3
        // Cash: 20000 + 30000 + 10000 = 60000, txCount=2
        assertAccountBalance(bankId, 5_025_000L, 3L);
        assertAccountBalance(cashId, 60_000L, 2L);

        // Update EXPENSE: reassign to Cash and change amount to 15000
        mockMvc.perform(put("/api/v1/transactions/{id}", expenseId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":15000,"merchant":"Zomato","txDate":"2026-12-10","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, cashId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(cashId));

        assertAccountBalance(bankId, 5_070_000L, 2L);
        assertAccountBalance(cashId, 45_000L, 3L);

        // Switch TRANSFER -> EXPENSE on Cash (clears fromAccountId/toAccountId, sets accountId/categoryId)
        mockMvc.perform(put("/api/v1/transactions/{id}", transferId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":5000,"merchant":"Supermarket","txDate":"2026-12-11","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_GROCERIES_ID, cashId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classification").value("EXPENSE"))
                .andExpect(jsonPath("$.fromAccountId").doesNotExist())
                .andExpect(jsonPath("$.toAccountId").doesNotExist());

        // Bank: 100000 + 5000000 = 5100000, txCount=1
        // Cash: 20000 + 10000 - 15000 - 5000 = 10000, txCount=3
        assertAccountBalance(bankId, 5_100_000L, 1L);
        assertAccountBalance(cashId, 10_000L, 3L);

        // Delete all transactions and confirm balances return to opening balances and accounts can be deleted
        mockMvc.perform(delete("/api/v1/transactions/{id}", incomeId)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/transactions/{id}", expenseId)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/transactions/{id}", transferId)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/transactions/{id}", loanId)).andExpect(status().isNoContent());

        assertAccountBalance(bankId, 100_000L, 0L);
        assertAccountBalance(cashId, 20_000L, 0L);

        mockMvc.perform(delete("/api/v1/accounts/{id}", bankId)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/accounts/{id}", cashId)).andExpect(status().isNoContent());
    }

    @Test
    void filteringSortingPaginationOwnershipArchivedCategoryAndDeletionProtection() throws Exception {
        String bankId = createAccount("Main Bank", "bank", 50_000L);
        String walletId = createAccount("Wallet", "wallet", 10_000L);

        // Create and archive a custom category
        MvcResult customCatRes = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Coffee","type":"expense"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String customCatId = readId(customCatRes);

        // Create transaction with active custom category -> category cannot be deleted (409)
        MvcResult coffeeTxRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":2500,"merchant":"Blue Tokai","txDate":"2026-12-01","categoryId":"%s","accountId":"%s","description":"Morning espresso"}
                                """.formatted(customCatId, bankId)))
                .andExpect(status().isCreated())
                .andReturn();
        String coffeeTxId = readId(coffeeTxRes);

        mockMvc.perform(delete("/api/v1/categories/{id}", customCatId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-in-use"));

        // Archive custom category -> new tx rejected (409), existing tx update preserving it succeeds (200)
        mockMvc.perform(post("/api/v1/categories/{id}/archive", customCatId))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":1000,"merchant":"Third Wave","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(customCatId, bankId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-archived"));

        mockMvc.perform(put("/api/v1/transactions/{id}", coffeeTxId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":3000,"merchant":"Blue Tokai","txDate":"2026-12-01","categoryId":"%s","accountId":"%s","description":"Morning espresso"}
                                """.formatted(customCatId, bankId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountPaise").value(3000));

        // Add transfer & income for filtering/sorting/pagination
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":5000,"txDate":"2026-12-05","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(bankId, walletId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"INCOME","amountPaise":90000,"merchant":"Salary Dec","txDate":"2026-12-10","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_INCOME_SALARY_ID, bankId)))
                .andExpect(status().isCreated());

        // Filter by accountId=walletId includes TRANSFER where wallet is destination
        mockMvc.perform(get("/api/v1/transactions").param("accountId", walletId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].classification").value("TRANSFER"));

        // Search q matches description
        mockMvc.perform(get("/api/v1/transactions").param("q", "espresso"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(coffeeTxId));

        // Pagination & sort
        mockMvc.perform(get("/api/v1/transactions")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "amountPaise,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items[0].amountPaise").value(3000))
                .andExpect(jsonPath("$.items[1].amountPaise").value(5000));

        // Foreign user transaction isolation (404 on GET, PUT, DELETE)
        UUID otherUserId = UUID.randomUUID();
        UUID otherAccId = UUID.randomUUID();
        UUID otherTxId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'tx-other@paisasync.local', 'Other')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO accounts (id, user_id, name, name_normalized, type, opening_balance_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Other Acc', 'other acc', 'bank', 0)",
                otherAccId.toString(), otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, category_id, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'EXPENSE', 'debit', 1000, 'Hidden', '2026-12-01', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                otherTxId.toString(), otherUserId.toString(), BUILT_IN_EXPENSE_FOOD_ID, otherAccId.toString()
        );

        mockMvc.perform(get("/api/v1/transactions/{id}", otherTxId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("transaction-not-found"));

        mockMvc.perform(put("/api/v1/transactions/{id}", otherTxId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":1000,"merchant":"Hijack","txDate":"2026-12-01","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("transaction-not-found"));

        mockMvc.perform(delete("/api/v1/transactions/{id}", otherTxId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("transaction-not-found"));
    }

    @Test
    void foreignReferenceOwnershipReturns404WithoutPersisting() throws Exception {
        String ownBankId = createAccount("Own Bank", "bank", 50_000L);
        String ownCashId = createAccount("Own Cash", "cash", 10_000L);

        MvcResult ownTxRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":1200,"merchant":"Original","txDate":"2026-12-01","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, ownBankId)))
                .andExpect(status().isCreated())
                .andReturn();
        String ownTxId = readId(ownTxRes);

        UUID otherUserId = UUID.randomUUID();
        UUID otherAccountId = UUID.randomUUID();
        UUID otherCategoryId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (UUID_TO_BIN(?), 'ref-other@paisasync.local', 'Ref Other')",
                otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO accounts (id, user_id, name, name_normalized, type, opening_balance_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Foreign Bank', 'foreign bank', 'bank', 0)",
                otherAccountId.toString(), otherUserId.toString()
        );
        jdbcTemplate.update(
                "INSERT INTO categories (id, user_id, code, name, name_normalized, type, is_built_in, is_archived, icon_key, accent_class) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), NULL, 'Foreign Cat', 'foreign cat', 'expense', FALSE, FALSE, 'banknote', 'bg-accent/10 text-accent')",
                otherCategoryId.toString(), otherUserId.toString()
        );

        // POST with foreign accountId, fromAccountId, toAccountId, categoryId
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":500,"merchant":"Bad Acc","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, otherAccountId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":500,"txDate":"2026-12-02","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(otherAccountId, ownCashId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":500,"txDate":"2026-12-02","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(ownBankId, otherAccountId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":500,"merchant":"Bad Cat","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(otherCategoryId, ownBankId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));

        // Confirm no foreign-reference POSTs persisted
        mockMvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // PUT with foreign accountId, fromAccountId, toAccountId, categoryId
        mockMvc.perform(put("/api/v1/transactions/{id}", ownTxId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":9999,"merchant":"Tampered","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, otherAccountId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(put("/api/v1/transactions/{id}", ownTxId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":9999,"txDate":"2026-12-02","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(otherAccountId, ownCashId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(put("/api/v1/transactions/{id}", ownTxId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":9999,"txDate":"2026-12-02","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(ownBankId, otherAccountId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account-not-found"));

        mockMvc.perform(put("/api/v1/transactions/{id}", ownTxId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":9999,"merchant":"Tampered","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(otherCategoryId, ownBankId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("category-not-found"));

        // Confirm existing transaction remained unchanged
        mockMvc.perform(get("/api/v1/transactions/{id}", ownTxId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchant").value("Original"))
                .andExpect(jsonPath("$.amountPaise").value(1200))
                .andExpect(jsonPath("$.accountId").value(ownBankId))
                .andExpect(jsonPath("$.categoryId").value(BUILT_IN_EXPENSE_FOOD_ID));
    }

    @Test
    void financialEdgeCasesSwitchesLegacyConflictArchivedAndTransferDelete() throws Exception {
        String bankId = createAccount("Edge Bank", "bank", 100_000L);
        String cashId = createAccount("Edge Cash", "cash", 50_000L);

        // Legacy-only credit resolves to INCOME
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"legacyType":"credit","amountPaise":40000,"merchant":"Legacy Bonus","txDate":"2026-12-01","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_INCOME_SALARY_ID, bankId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classification").value("INCOME"))
                .andExpect(jsonPath("$.legacyType").value("credit"));

        // Conflicting classification and legacyType returns 400
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","legacyType":"credit","amountPaise":1000,"merchant":"Conflict","txDate":"2026-12-01","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("classification-legacy-type-mismatch"));

        // Create EXPENSE -> switch to TRANSFER
        MvcResult txRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":10000,"merchant":"Initial Expense","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isCreated())
                .andReturn();
        String txId = readId(txRes);

        mockMvc.perform(put("/api/v1/transactions/{id}", txId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":15000,"txDate":"2026-12-02","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(bankId, cashId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classification").value("TRANSFER"))
                .andExpect(jsonPath("$.legacyType").value("debit"))
                .andExpect(jsonPath("$.categoryId").doesNotExist())
                .andExpect(jsonPath("$.accountId").doesNotExist())
                .andExpect(jsonPath("$.fromAccountId").value(bankId))
                .andExpect(jsonPath("$.toAccountId").value(cashId));

        // Bank: 100000 + 40000 - 15000 = 125000, txCount=2
        // Cash: 50000 + 15000 = 65000, txCount=1
        assertAccountBalance(bankId, 125_000L, 2L);
        assertAccountBalance(cashId, 65_000L, 1L);

        // Switch TRANSFER -> INCOME on Cash
        mockMvc.perform(put("/api/v1/transactions/{id}", txId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"INCOME","amountPaise":25000,"merchant":"Reclassified Income","txDate":"2026-12-02","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_INCOME_SALARY_ID, cashId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classification").value("INCOME"))
                .andExpect(jsonPath("$.legacyType").value("credit"))
                .andExpect(jsonPath("$.fromAccountId").doesNotExist())
                .andExpect(jsonPath("$.toAccountId").doesNotExist())
                .andExpect(jsonPath("$.accountId").value(cashId));

        // Bank: 100000 + 40000 = 140000, txCount=1
        // Cash: 50000 + 25000 = 75000, txCount=1
        assertAccountBalance(bankId, 140_000L, 1L);
        assertAccountBalance(cashId, 75_000L, 1L);

        // Replace existing category with a different archived category -> 409
        MvcResult archivedCatRes = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Retired Cat","type":"expense"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String archivedCatId = readId(archivedCatRes);

        mockMvc.perform(post("/api/v1/categories/{id}/archive", archivedCatId))
                .andExpect(status().isOk());

        MvcResult expForArchiveRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":5000,"merchant":"Lunch","txDate":"2026-12-03","categoryId":"%s","accountId":"%s"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isCreated())
                .andReturn();
        String expForArchiveId = readId(expForArchiveRes);

        mockMvc.perform(put("/api/v1/transactions/{id}", expForArchiveId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":5000,"merchant":"Lunch","txDate":"2026-12-03","categoryId":"%s","accountId":"%s"}
                                """.formatted(archivedCatId, bankId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("category-archived"));

        // Add one TRANSFER while other transactions remain, then delete only the TRANSFER
        MvcResult transferToDeleteRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"TRANSFER","amountPaise":20000,"txDate":"2026-12-04","fromAccountId":"%s","toAccountId":"%s"}
                                """.formatted(bankId, cashId)))
                .andExpect(status().isCreated())
                .andReturn();
        String transferToDeleteId = readId(transferToDeleteRes);

        // Before delete:
        // Bank: 140000 - 5000 - 20000 = 115000, txCount=3
        // Cash: 75000 + 20000 = 95000, txCount=2
        assertAccountBalance(bankId, 115_000L, 3L);
        assertAccountBalance(cashId, 95_000L, 2L);

        mockMvc.perform(delete("/api/v1/transactions/{id}", transferToDeleteId))
                .andExpect(status().isNoContent());

        // After delete (remaining transactions still intact):
        // Bank: 140000 - 5000 = 135000, txCount=2
        // Cash: 75000, txCount=1
        assertAccountBalance(bankId, 135_000L, 2L);
        assertAccountBalance(cashId, 75_000L, 1L);
    }

    @Test
    void searchEscapesLikeWildcardsLiterally() throws Exception {
        String bankId = createAccount("Search Bank", "bank", 10_000L);

        MvcResult pctRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":1000,"merchant":"100%% Organic","txDate":"2026-12-01","categoryId":"%s","accountId":"%s","description":"literal_underscore"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isCreated())
                .andReturn();
        String pctId = readId(pctRes);

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":1000,"merchant":"1000 Organic","txDate":"2026-12-02","categoryId":"%s","accountId":"%s","description":"literalXunderscore"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isCreated());

        MvcResult slashRes = mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":1000,"merchant":"Back\\\\slash Store","txDate":"2026-12-03","categoryId":"%s","accountId":"%s","description":"ordinary note"}
                                """.formatted(BUILT_IN_EXPENSE_FOOD_ID, bankId)))
                .andExpect(status().isCreated())
                .andReturn();
        String slashId = readId(slashRes);

        mockMvc.perform(get("/api/v1/transactions").param("q", "100%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(pctId));

        mockMvc.perform(get("/api/v1/transactions").param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(pctId));

        mockMvc.perform(get("/api/v1/transactions").param("q", "literal_underscore"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(pctId));

        mockMvc.perform(get("/api/v1/transactions").param("q", "_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(pctId));

        mockMvc.perform(get("/api/v1/transactions").param("q", "back\\slash"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(slashId));

        mockMvc.perform(get("/api/v1/transactions").param("q", "ordinary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(slashId));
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

    private void assertAccountBalance(String accountId, long expectedBalancePaise, long expectedTxCount) throws Exception {
        mockMvc.perform(get("/api/v1/accounts/{id}", accountId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise").value(expectedBalancePaise))
                .andExpect(jsonPath("$.transactionCount").value(expectedTxCount));
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("id").asText();
    }
}
