package com.paisasync.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paisasync.api.account.AccountRepository.AccountLedgerProjection;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AccountServiceTest {

    private AccountRepository accountRepository;
    private CurrentUserProvider currentUserProvider;
    private AccountService accountService;
    private UUID userId;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        currentUserProvider = mock(CurrentUserProvider.class);
        userId = CurrentUserProvider.DEV_USER_ID;
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        accountService = new AccountService(accountRepository, currentUserProvider);
    }

    @Test
    void listAccountsDerivesBalancesAndDefaultsZeroWhenNoTransactions() {
        UUID hdfcId = UUID.randomUUID();
        UUID cashId = UUID.randomUUID();
        AccountEntity hdfc = new AccountEntity(hdfcId, userId, "HDFC Bank", "hdfc bank", AccountType.bank, 100_000L);
        AccountEntity cash = new AccountEntity(cashId, userId, "Cash", "cash", AccountType.cash, 5_000L);

        AccountLedgerProjection hdfcLedger = new AccountLedgerProjection() {
            @Override
            public String getAccountId() {
                return hdfcId.toString();
            }

            @Override
            public long getNetTxPaise() {
                return -25_000L;
            }

            @Override
            public long getTxCount() {
                return 3L;
            }
        };

        when(accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(userId)).thenReturn(List.of(hdfc, cash));
        when(accountRepository.summarizeLedgerByUserId(userId.toString())).thenReturn(List.of(hdfcLedger));

        List<AccountResponse> responses = accountService.listAccounts();

        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).balancePaise()).isEqualTo(75_000L);
        assertThat(responses.get(0).transactionCount()).isEqualTo(3L);
        assertThat(responses.get(1).balancePaise()).isEqualTo(5_000L);
        assertThat(responses.get(1).transactionCount()).isZero();
    }

    @Test
    void createAccountTrimsNameAndRejectsDuplicateNormalizedName() {
        when(accountRepository.existsByUserIdAndNameNormalized(userId, "hdfc bank")).thenReturn(false);
        when(accountRepository.saveAndFlush(any(AccountEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        AccountResponse created = accountService.createAccount(
                new AccountRequest("  HDFC Bank  ", AccountType.bank, 250_000L)
        );
        assertThat(created.name()).isEqualTo("HDFC Bank");
        assertThat(created.openingBalancePaise()).isEqualTo(250_000L);
        assertThat(created.balancePaise()).isEqualTo(250_000L);

        when(accountRepository.existsByUserIdAndNameNormalized(userId, "hdfc bank")).thenReturn(true);
        assertThatThrownBy(() -> accountService.createAccount(
                new AccountRequest("hdfc bank", AccountType.savings, 0L)
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("account-already-exists");
                });
    }

    @Test
    void deleteAccountRejectsWhenLinkedTransactionsExist() {
        UUID accountId = UUID.randomUUID();
        AccountEntity entity = new AccountEntity(accountId, userId, "Wallet", "wallet", AccountType.wallet, 1_000L);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(entity));
        when(accountRepository.countLinkedTransactions(userId.toString(), accountId.toString())).thenReturn(2L);

        assertThatThrownBy(() -> accountService.deleteAccount(accountId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("account-in-use");
                });
    }

    @Test
    void deleteAccountSucceedsWhenUnused() {
        UUID accountId = UUID.randomUUID();
        AccountEntity entity = new AccountEntity(accountId, userId, "Wallet", "wallet", AccountType.wallet, 1_000L);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(entity));
        when(accountRepository.countLinkedTransactions(userId.toString(), accountId.toString())).thenReturn(0L);

        accountService.deleteAccount(accountId);
        verify(accountRepository).delete(entity);
        verify(accountRepository).flush();
    }
}
