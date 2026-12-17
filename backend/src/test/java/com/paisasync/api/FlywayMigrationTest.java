package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.user.UserEntity;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class FlywayMigrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void flywaySeedsDefaultUserAnd31BuiltInCategoriesAndMapsUuidBinary16() {
        UserEntity devUser = entityManager.find(UserEntity.class, CurrentUserProvider.DEV_USER_ID);
        assertThat(devUser).isNotNull();
        assertThat(devUser.getEmail()).isEqualTo("dev@paisasync.local");

        String hexId = jdbcTemplate.queryForObject(
                "SELECT HEX(id) FROM users WHERE email = 'dev@paisasync.local'",
                String.class
        );
        assertThat(hexId).isEqualTo("00000000000000000000000000000001");

        Integer expenseBuiltIns = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE is_built_in = TRUE AND user_id IS NULL AND type = 'expense'",
                Integer.class
        );
        Integer incomeBuiltIns = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE is_built_in = TRUE AND user_id IS NULL AND type = 'income'",
                Integer.class
        );
        assertThat(expenseBuiltIns).isEqualTo(18);
        assertThat(incomeBuiltIns).isEqualTo(13);

        Integer demoAccounts = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accounts", Integer.class);
        Integer demoTransactions = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM transactions", Integer.class);
        assertThat(demoAccounts).isZero();
        assertThat(demoTransactions).isZero();
    }

    @Test
    void transactionCheckConstraintsRejectMalformedRows() {
        UUID txId = UUID.randomUUID();
        UUID accId = UUID.randomUUID();

        jdbcTemplate.update(
                "INSERT INTO accounts (id, user_id, name, name_normalized, type, opening_balance_paise) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Check Acc', 'check acc', 'bank', 0)",
                accId.toString(),
                CurrentUserProvider.DEV_USER_ID.toString()
        );

        // Same-account TRANSFER must be rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, from_account_id, to_account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'TRANSFER', 'debit', 1000, 'Self', '2026-12-01', UUID_TO_BIN(?), UUID_TO_BIN(?))",
                txId.toString(),
                CurrentUserProvider.DEV_USER_ID.toString(),
                accId.toString(),
                accId.toString()
        )).isInstanceOf(DataIntegrityViolationException.class);

        // EXPENSE without category_id must be rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'EXPENSE', 'debit', 1000, 'NoCat', '2026-12-01', UUID_TO_BIN(?))",
                UUID.randomUUID().toString(),
                CurrentUserProvider.DEV_USER_ID.toString(),
                accId.toString()
        )).isInstanceOf(DataIntegrityViolationException.class);

        // Non-positive amount must be rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO transactions (id, user_id, classification, legacy_type, amount_paise, merchant, tx_date, account_id) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'LOAN_RECEIVED', 'credit', 0, 'Lender', '2026-12-01', UUID_TO_BIN(?))",
                UUID.randomUUID().toString(),
                CurrentUserProvider.DEV_USER_ID.toString(),
                accId.toString()
        )).isInstanceOf(DataIntegrityViolationException.class);
    }
}
