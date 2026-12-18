package com.paisasync.api.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.account.AccountType;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TransactionServiceTest {

    private TransactionRepository transactionRepository;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private TransactionService transactionService;

    private UUID userId;
    private UUID accountId;
    private UUID secondAccountId;
    private UUID expenseCatId;
    private UUID incomeCatId;
    private UUID archivedCatId;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);

        userId = CurrentUserProvider.DEV_USER_ID;
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        when(transactionRepository.saveAndFlush(any(TransactionEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        accountId = UUID.randomUUID();
        secondAccountId = UUID.randomUUID();
        expenseCatId = UUID.randomUUID();
        incomeCatId = UUID.randomUUID();
        archivedCatId = UUID.randomUUID();

        when(accountRepository.findByIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(new AccountEntity(accountId, userId, "HDFC", "hdfc", AccountType.bank, 0)));
        when(accountRepository.findByIdAndUserId(secondAccountId, userId))
                .thenReturn(Optional.of(new AccountEntity(secondAccountId, userId, "Cash", "cash", AccountType.cash, 0)));

        when(categoryRepository.findVisibleById(expenseCatId, userId))
                .thenReturn(Optional.of(new CategoryEntity(
                        expenseCatId, null, "food", "Food", "food", CategoryType.expense, true, false, "utensils", "bg-accent/10 text-accent"
                )));
        when(categoryRepository.findVisibleById(incomeCatId, userId))
                .thenReturn(Optional.of(new CategoryEntity(
                        incomeCatId, null, "salary", "Salary", "salary", CategoryType.income, true, false, "briefcase", "bg-pos/10 text-pos"
                )));
        when(categoryRepository.findVisibleById(archivedCatId, userId))
                .thenReturn(Optional.of(new CategoryEntity(
                        archivedCatId, userId, null, "Old Cat", "old cat", CategoryType.expense, false, true, "banknote", "bg-accent/10 text-accent"
                )));

        transactionService = new TransactionService(
                transactionRepository, accountRepository, categoryRepository, currentUserProvider
        );
    }

    @Test
    void resolvesLegacyTypesAndRejectsMissingOrConflictingClassification() {
        TransactionResponse legacyCredit = transactionService.createTransaction(new TransactionRequest(
                null, LegacyTransactionType.credit, 50_000L, "Client", LocalDate.of(2026, 12, 1),
                incomeCatId, accountId, null, null, null
        ));
        assertThat(legacyCredit.classification()).isEqualTo(TransactionClassification.INCOME);
        assertThat(legacyCredit.legacyType()).isEqualTo(LegacyTransactionType.credit);

        TransactionResponse legacyDebit = transactionService.createTransaction(new TransactionRequest(
                null, LegacyTransactionType.debit, 12_000L, "Cafe", LocalDate.of(2026, 12, 1),
                expenseCatId, accountId, null, null, null
        ));
        assertThat(legacyDebit.classification()).isEqualTo(TransactionClassification.EXPENSE);
        assertThat(legacyDebit.legacyType()).isEqualTo(LegacyTransactionType.debit);

        assertThatThrownBy(() -> transactionService.createTransaction(new TransactionRequest(
                null, null, 1_000L, "X", LocalDate.of(2026, 12, 1),
                expenseCatId, accountId, null, null, null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("missing-classification"));

        assertThatThrownBy(() -> transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.EXPENSE, LegacyTransactionType.credit, 1_000L, "X", LocalDate.of(2026, 12, 1),
                expenseCatId, accountId, null, null, null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("classification-legacy-type-mismatch"));
    }

    @Test
    void enforcesTransferAndLoanReceivedStructuralRules() {
        TransactionResponse transfer = transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.TRANSFER, null, 25_000L, null, LocalDate.of(2026, 12, 2),
                null, null, accountId, secondAccountId, "  ATM withdrawal  "
        ));
        assertThat(transfer.legacyType()).isEqualTo(LegacyTransactionType.debit);
        assertThat(transfer.merchant()).isEqualTo("Transfer: HDFC \u2192 Cash");
        assertThat(transfer.description()).isEqualTo("ATM withdrawal");

        assertThatThrownBy(() -> transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.TRANSFER, null, 1_000L, null, LocalDate.of(2026, 12, 2),
                null, null, accountId, accountId, null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("same-account-transfer"));

        assertThatThrownBy(() -> transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.LOAN_RECEIVED, null, 10_000L, "Friend", LocalDate.of(2026, 12, 2),
                incomeCatId, accountId, null, null, null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("invalid-transaction-structure"));
    }

    @Test
    void archivedCategoryRejectedOnCreateButPreservedOnUpdate() {
        assertThatThrownBy(() -> transactionService.createTransaction(new TransactionRequest(
                TransactionClassification.EXPENSE, null, 5_000L, "Shop", LocalDate.of(2026, 12, 3),
                archivedCatId, accountId, null, null, null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("category-archived");
                });

        UUID txId = UUID.randomUUID();
        TransactionEntity existing = new TransactionEntity(
                txId, userId, TransactionClassification.EXPENSE, LegacyTransactionType.debit,
                5_000L, "Shop", LocalDate.of(2026, 12, 3), archivedCatId, accountId, null, null, null
        );
        when(transactionRepository.findByIdAndUserId(txId, userId)).thenReturn(Optional.of(existing));

        TransactionResponse preserved = transactionService.updateTransaction(txId, new TransactionRequest(
                TransactionClassification.EXPENSE, null, 6_000L, "Updated Shop", LocalDate.of(2026, 12, 4),
                archivedCatId, accountId, null, null, null
        ));
        assertThat(preserved.amountPaise()).isEqualTo(6_000L);
        assertThat(preserved.categoryId()).isEqualTo(archivedCatId);

        TransactionResponse replaced = transactionService.updateTransaction(txId, new TransactionRequest(
                TransactionClassification.EXPENSE, null, 6_000L, "Updated Shop", LocalDate.of(2026, 12, 4),
                expenseCatId, accountId, null, null, null
        ));
        assertThat(replaced.categoryId()).isEqualTo(expenseCatId);
    }

    @Test
    void validatesListQueryParameters() {
        assertThatThrownBy(() -> transactionService.listTransactions(
                null, null, null, null, null, null, -1, 20, "txDate,desc"
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("invalid-parameter"));

        assertThatThrownBy(() -> transactionService.listTransactions(
                null, null, null, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), null, 0, 20, "txDate,desc"
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("invalid-date-range"));

        assertThatThrownBy(() -> transactionService.listTransactions(
                null, null, null, null, null, null, 0, 20, "unknownField,desc"
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("invalid-parameter"));
    }
}
