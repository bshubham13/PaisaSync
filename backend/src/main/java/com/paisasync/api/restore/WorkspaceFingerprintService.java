package com.paisasync.api.restore;

import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.budget.BudgetEntity;
import com.paisasync.api.budget.BudgetRepository;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Computes a deterministic, length-prefixed SHA-256 digest over all user-scoped
 * accounts, custom categories, budgets, and transactions in canonical ID order.
 */
@Service
public class WorkspaceFingerprintService {

    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final BudgetRepository budgetRepository;
    private final TransactionRepository transactionRepository;

    public WorkspaceFingerprintService(
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            BudgetRepository budgetRepository,
            TransactionRepository transactionRepository
    ) {
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.budgetRepository = budgetRepository;
        this.transactionRepository = transactionRepository;
    }

    public String computeFingerprint(UUID userId) {
        List<AccountEntity> accounts = accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(userId)
                .stream()
                .sorted(Comparator.comparing(a -> a.getId().toString()))
                .toList();

        List<CategoryEntity> customCategories = categoryRepository.findVisibleCategories(userId, null, true)
                .stream()
                .filter(c -> !c.isBuiltIn() && userId.equals(c.getUserId()))
                .sorted(Comparator.comparing(c -> c.getId().toString()))
                .toList();

        List<BudgetEntity> budgets = budgetRepository.findAllByUserIdOrderByMonthKeyDescCategoryIdAsc(userId)
                .stream()
                .sorted(Comparator.comparing(b -> b.getId().toString()))
                .toList();

        List<TransactionEntity> transactions = transactionRepository.findAllByUserIdOrderByIdAsc(userId);

        MessageDigest digest = newSha256();
        feedString(digest, "V1");
        feedInt(digest, accounts.size());
        for (AccountEntity a : accounts) {
            feedString(digest, "A");
            feedUuid(digest, a.getId());
            feedString(digest, a.getNameNormalized());
            feedString(digest, a.getType().name());
            feedLong(digest, a.getOpeningBalancePaise());
        }

        feedInt(digest, customCategories.size());
        for (CategoryEntity c : customCategories) {
            feedString(digest, "C");
            feedUuid(digest, c.getId());
            feedString(digest, c.getType().name());
            feedString(digest, c.getNameNormalized());
            feedBool(digest, c.isArchived());
            feedString(digest, c.getIconKey());
            feedString(digest, c.getAccentClass());
        }

        feedInt(digest, budgets.size());
        for (BudgetEntity b : budgets) {
            feedString(digest, "B");
            feedUuid(digest, b.getId());
            feedString(digest, b.getMonthKey());
            feedUuid(digest, b.getCategoryId());
            feedLong(digest, b.getLimitPaise());
        }

        feedInt(digest, transactions.size());
        for (TransactionEntity t : transactions) {
            feedString(digest, "T");
            feedUuid(digest, t.getId());
            feedString(digest, t.getClassification().name());
            feedString(digest, t.getLegacyType().name());
            feedLong(digest, t.getAmountPaise());
            feedString(digest, t.getMerchant());
            feedString(digest, t.getTxDate().toString());
            feedUuid(digest, t.getCategoryId());
            feedUuid(digest, t.getAccountId());
            feedUuid(digest, t.getFromAccountId());
            feedUuid(digest, t.getToAccountId());
            feedString(digest, t.getDescription());
        }

        return HexFormat.of().formatHex(digest.digest());
    }

    private static void feedUuid(MessageDigest digest, UUID id) {
        feedString(digest, id == null ? null : id.toString());
    }

    private static void feedBool(MessageDigest digest, boolean val) {
        feedString(digest, val ? "1" : "0");
    }

    private static void feedInt(MessageDigest digest, int val) {
        feedString(digest, Integer.toString(val));
    }

    private static void feedLong(MessageDigest digest, long val) {
        feedString(digest, Long.toString(val));
    }

    private static void feedString(MessageDigest digest, String value) {
        if (value == null) {
            digest.update((byte) 'N');
            return;
        }
        digest.update((byte) 'V');
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFC);
        byte[] utf8 = normalized.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(utf8.length).array());
        digest.update(utf8);
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
