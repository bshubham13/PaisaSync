package com.paisasync.api.account;

import com.paisasync.api.account.AccountRepository.AccountLedgerProjection;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Domain service for managing user accounts and deriving ledger balances. */
@Service
public class AccountService {

    private static final int MAX_NAME_LENGTH = 40;

    private final AccountRepository accountRepository;
    private final CurrentUserProvider currentUserProvider;

    public AccountService(AccountRepository accountRepository, CurrentUserProvider currentUserProvider) {
        this.accountRepository = accountRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listAccounts() {
        UUID userId = currentUserProvider.getCurrentUserId();
        List<AccountEntity> accounts = accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(userId);
        Map<UUID, LedgerSummary> ledgerByAccount = loadLedgerMap(userId);

        return accounts.stream()
                .map(account -> toResponse(account, ledgerByAccount.getOrDefault(account.getId(), LedgerSummary.EMPTY)))
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(UUID accountId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        AccountEntity account = findOwnedAccount(accountId, userId);
        LedgerSummary summary = loadLedgerMap(userId).getOrDefault(account.getId(), LedgerSummary.EMPTY);
        return toResponse(account, summary);
    }

    @Transactional
    public AccountResponse createAccount(AccountRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        String trimmedName = normalizeAndValidateName(request.name());
        String normalizedName = normalizeForComparison(trimmedName);

        if (accountRepository.existsByUserIdAndNameNormalized(userId, normalizedName)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "account-already-exists",
                    "An account with this name already exists"
            );
        }

        AccountEntity entity = new AccountEntity(
                UUID.randomUUID(),
                userId,
                trimmedName,
                normalizedName,
                request.type(),
                request.openingBalancePaise()
        );
        AccountEntity saved = accountRepository.saveAndFlush(entity);
        return toResponse(saved, LedgerSummary.EMPTY);
    }

    @Transactional
    public AccountResponse updateAccount(UUID accountId, AccountRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        AccountEntity account = findOwnedAccount(accountId, userId);

        String trimmedName = normalizeAndValidateName(request.name());
        String normalizedName = normalizeForComparison(trimmedName);

        if (accountRepository.existsByUserIdAndNameNormalizedAndIdNot(userId, normalizedName, accountId)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "account-already-exists",
                    "An account with this name already exists"
            );
        }

        account.updateDetails(trimmedName, normalizedName, request.type(), request.openingBalancePaise());
        AccountEntity saved = accountRepository.saveAndFlush(account);
        LedgerSummary summary = loadLedgerMap(userId).getOrDefault(saved.getId(), LedgerSummary.EMPTY);
        return toResponse(saved, summary);
    }

    @Transactional
    public void deleteAccount(UUID accountId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        AccountEntity account = findOwnedAccount(accountId, userId);

        long linkedCount = accountRepository.countLinkedTransactions(userId.toString(), accountId.toString());
        if (linkedCount > 0) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "account-in-use",
                    "Accounts with linked transactions cannot be deleted"
            );
        }

        accountRepository.delete(account);
        accountRepository.flush();
    }

    private AccountEntity findOwnedAccount(UUID accountId, UUID userId) {
        return accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "account-not-found",
                        "Account not found"
                ));
    }

    private Map<UUID, LedgerSummary> loadLedgerMap(UUID userId) {
        List<AccountLedgerProjection> projections = accountRepository.summarizeLedgerByUserId(userId.toString());
        return projections.stream()
                .collect(Collectors.toMap(
                        p -> UUID.fromString(p.getAccountId()),
                        p -> new LedgerSummary(p.getNetTxPaise(), p.getTxCount())
                ));
    }

    private static String normalizeAndValidateName(String rawName) {
        String trimmed = rawName == null ? "" : rawName.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-account-name",
                    "Account name must be between 1 and 40 characters"
            );
        }
        return trimmed;
    }

    private static String normalizeForComparison(String trimmedName) {
        return trimmedName.toLowerCase(Locale.ROOT);
    }

    private static AccountResponse toResponse(AccountEntity account, LedgerSummary summary) {
        long derivedBalance = account.getOpeningBalancePaise() + summary.netTxPaise();
        return new AccountResponse(
                account.getId(),
                account.getName(),
                account.getType(),
                account.getOpeningBalancePaise(),
                derivedBalance,
                summary.txCount(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }

    private record LedgerSummary(long netTxPaise, long txCount) {
        private static final LedgerSummary EMPTY = new LedgerSummary(0L, 0L);
    }
}
