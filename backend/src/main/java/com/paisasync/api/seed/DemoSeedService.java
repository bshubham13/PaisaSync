package com.paisasync.api.seed;

import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.account.AccountType;
import com.paisasync.api.budget.BudgetEntity;
import com.paisasync.api.budget.BudgetRepository;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.transaction.LegacyTransactionType;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explicit, disabled-by-default, idempotent demo data seeder for the fixed development user.
 * Never executes on startup and never updates, deletes, or truncates existing records.
 */
@Service
public class DemoSeedService {

    // Reserved deterministic demo account UUIDs (30000000-...)
    static final UUID ACC_HDFC_SALARY = UUID.fromString("30000000-0000-0000-0000-000000000001");
    static final UUID ACC_ICICI_SAVINGS = UUID.fromString("30000000-0000-0000-0000-000000000002");
    static final UUID ACC_PAYTM_WALLET = UUID.fromString("30000000-0000-0000-0000-000000000003");
    static final UUID ACC_CASH = UUID.fromString("30000000-0000-0000-0000-000000000004");

    // Existing built-in expense category UUIDs from V2__seed_defaults.sql
    private static final UUID CAT_BILLS = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID CAT_ENTERTAINMENT = UUID.fromString("10000000-0000-0000-0000-000000000003");
    private static final UUID CAT_FOOD = UUID.fromString("10000000-0000-0000-0000-000000000004");
    private static final UUID CAT_FUEL = UUID.fromString("10000000-0000-0000-0000-000000000005");
    private static final UUID CAT_GROCERIES = UUID.fromString("10000000-0000-0000-0000-000000000006");
    private static final UUID CAT_HEALTH = UUID.fromString("10000000-0000-0000-0000-000000000007");
    private static final UUID CAT_INVESTMENT = UUID.fromString("10000000-0000-0000-0000-000000000009");
    private static final UUID CAT_RENT = UUID.fromString("10000000-0000-0000-0000-000000000011");
    private static final UUID CAT_SHOPPING = UUID.fromString("10000000-0000-0000-0000-000000000012");
    private static final UUID CAT_TRANSPORT = UUID.fromString("10000000-0000-0000-0000-000000000013");
    private static final UUID CAT_SUBSCRIPTIONS = UUID.fromString("10000000-0000-0000-0000-000000000017");

    // Existing built-in income category UUIDs from V2__seed_defaults.sql
    private static final UUID CAT_SALARY = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID CAT_FREELANCE = UUID.fromString("20000000-0000-0000-0000-000000000003");
    private static final UUID CAT_REWARDS = UUID.fromString("20000000-0000-0000-0000-000000000010");

    private static final List<AccountSpec> DEMO_ACCOUNTS = List.of(
            new AccountSpec(ACC_HDFC_SALARY, "HDFC Salary", AccountType.bank, 12_500_000L),
            new AccountSpec(ACC_ICICI_SAVINGS, "ICICI Savings", AccountType.savings, 25_000_000L),
            new AccountSpec(ACC_PAYTM_WALLET, "Paytm Wallet", AccountType.wallet, 450_000L),
            new AccountSpec(ACC_CASH, "Cash in Hand", AccountType.cash, 800_000L)
    );

    private static final List<TxSpec> DEMO_TRANSACTIONS = List.of(
            // 2026-07
            tx(1, TransactionClassification.INCOME, 8_500_000L, "Acme India Pvt Ltd", "2026-07-01", CAT_SALARY, ACC_HDFC_SALARY, null, null, "July salary"),
            tx(2, TransactionClassification.EXPENSE, 2_200_000L, "Prestige Apartments", "2026-07-03", CAT_RENT, ACC_HDFC_SALARY, null, null, "Monthly rent"),
            tx(3, TransactionClassification.EXPENSE, 480_000L, "DMart", "2026-07-08", CAT_GROCERIES, ACC_HDFC_SALARY, null, null, "Monthly groceries"),
            tx(4, TransactionClassification.TRANSFER, 1_500_000L, "Transfer: HDFC Salary \u2192 ICICI Savings", "2026-07-10", null, null, ACC_HDFC_SALARY, ACC_ICICI_SAVINGS, "Monthly savings"),

            // 2026-08
            tx(5, TransactionClassification.INCOME, 8_500_000L, "Acme India Pvt Ltd", "2026-08-01", CAT_SALARY, ACC_HDFC_SALARY, null, null, "August salary"),
            tx(6, TransactionClassification.EXPENSE, 2_200_000L, "Prestige Apartments", "2026-08-03", CAT_RENT, ACC_HDFC_SALARY, null, null, "Monthly rent"),
            tx(7, TransactionClassification.EXPENSE, 320_000L, "BESCOM", "2026-08-07", CAT_BILLS, ACC_HDFC_SALARY, null, null, "Electricity bill"),
            tx(8, TransactionClassification.EXPENSE, 210_000L, "IndianOil", "2026-08-14", CAT_FUEL, ACC_PAYTM_WALLET, null, null, "Fuel refill"),

            // 2026-09
            tx(9, TransactionClassification.INCOME, 8_500_000L, "Acme India Pvt Ltd", "2026-09-01", CAT_SALARY, ACC_HDFC_SALARY, null, null, "September salary"),
            tx(10, TransactionClassification.INCOME, 1_500_000L, "Upwork Client", "2026-09-12", CAT_FREELANCE, ACC_HDFC_SALARY, null, null, "API consulting"),
            tx(11, TransactionClassification.EXPENSE, 2_200_000L, "Prestige Apartments", "2026-09-03", CAT_RENT, ACC_HDFC_SALARY, null, null, "Monthly rent"),
            tx(12, TransactionClassification.EXPENSE, 1_000_000L, "Zerodha SIP", "2026-09-15", CAT_INVESTMENT, ACC_HDFC_SALARY, null, null, "Index fund SIP"),

            // 2026-10
            tx(13, TransactionClassification.INCOME, 8_500_000L, "Acme India Pvt Ltd", "2026-10-01", CAT_SALARY, ACC_HDFC_SALARY, null, null, "October salary"),
            tx(14, TransactionClassification.EXPENSE, 2_200_000L, "Prestige Apartments", "2026-10-03", CAT_RENT, ACC_HDFC_SALARY, null, null, "Monthly rent"),
            tx(15, TransactionClassification.EXPENSE, 540_000L, "Myntra", "2026-10-18", CAT_SHOPPING, ACC_HDFC_SALARY, null, null, "Festive clothes"),
            tx(16, TransactionClassification.TRANSFER, 250_000L, "Transfer: HDFC Salary \u2192 Paytm Wallet", "2026-10-20", null, null, ACC_HDFC_SALARY, ACC_PAYTM_WALLET, "Wallet top-up"),

            // 2026-11
            tx(17, TransactionClassification.INCOME, 8_500_000L, "Acme India Pvt Ltd", "2026-11-01", CAT_SALARY, ACC_HDFC_SALARY, null, null, "November salary"),
            tx(18, TransactionClassification.EXPENSE, 2_200_000L, "Prestige Apartments", "2026-11-03", CAT_RENT, ACC_HDFC_SALARY, null, null, "Monthly rent"),
            tx(19, TransactionClassification.EXPENSE, 420_000L, "Zomato", "2026-11-08", CAT_FOOD, ACC_PAYTM_WALLET, null, null, "Dining out"),
            tx(20, TransactionClassification.EXPENSE, 380_000L, "Blinkit", "2026-11-12", CAT_GROCERIES, ACC_HDFC_SALARY, null, null, "Weekly groceries"),
            tx(21, TransactionClassification.EXPENSE, 160_000L, "Uber", "2026-11-16", CAT_TRANSPORT, ACC_PAYTM_WALLET, null, null, "Office commute"),
            tx(22, TransactionClassification.EXPENSE, 180_000L, "PVR Cinemas", "2026-11-22", CAT_ENTERTAINMENT, ACC_HDFC_SALARY, null, null, "Movie night"),
            tx(23, TransactionClassification.TRANSFER, 300_000L, "Transfer: HDFC Salary \u2192 Cash in Hand", "2026-11-25", null, null, ACC_HDFC_SALARY, ACC_CASH, "ATM withdrawal"),

            // 2026-12
            tx(24, TransactionClassification.INCOME, 8_500_000L, "Acme India Pvt Ltd", "2026-12-01", CAT_SALARY, ACC_HDFC_SALARY, null, null, "December salary"),
            tx(25, TransactionClassification.INCOME, 120_000L, "CRED Cashback", "2026-12-04", CAT_REWARDS, ACC_HDFC_SALARY, null, null, "Card rewards"),
            tx(26, TransactionClassification.LOAN_RECEIVED, 1_000_000L, "Rohan Mehta", "2026-12-05", null, ACC_HDFC_SALARY, null, null, "Short-term friendly loan"),
            tx(27, TransactionClassification.EXPENSE, 460_000L, "Swiggy", "2026-12-06", CAT_FOOD, ACC_PAYTM_WALLET, null, null, "Weekend dinners"),
            tx(28, TransactionClassification.EXPENSE, 400_000L, "BigBasket", "2026-12-08", CAT_GROCERIES, ACC_HDFC_SALARY, null, null, "Groceries"),
            tx(29, TransactionClassification.EXPENSE, 290_000L, "Apollo Pharmacy", "2026-12-10", CAT_HEALTH, ACC_CASH, null, null, "Checkup & medicines"),
            tx(30, TransactionClassification.EXPENSE, 149_900L, "Netflix & Spotify", "2026-12-12", CAT_SUBSCRIPTIONS, ACC_HDFC_SALARY, null, null, "Monthly subscriptions"),
            tx(31, TransactionClassification.EXPENSE, 650_000L, "Amazon India", "2026-12-14", CAT_SHOPPING, ACC_HDFC_SALARY, null, null, "Headphones"),
            tx(32, TransactionClassification.EXPENSE, 280_000L, "Airtel Fiber", "2026-12-15", CAT_BILLS, ACC_HDFC_SALARY, null, null, "Broadband & mobile")
    );

    private static final List<BudgetSpec> DEMO_BUDGETS = List.of(
            // 2026-11
            budget(1, "2026-11", CAT_FOOD, 500_000L),          // 420k/500k = 84% (warning)
            budget(2, "2026-11", CAT_GROCERIES, 600_000L),     // 380k/600k = 63.3% (on_track)
            budget(3, "2026-11", CAT_TRANSPORT, 200_000L),     // 160k/200k = 80% (warning)
            budget(4, "2026-11", CAT_ENTERTAINMENT, 150_000L), // 180k/150k = 120% (exceeded)

            // 2026-12
            budget(5, "2026-12", CAT_FOOD, 500_000L),          // 460k/500k = 92% (warning)
            budget(6, "2026-12", CAT_GROCERIES, 600_000L),     // 400k/600k = 66.7% (on_track)
            budget(7, "2026-12", CAT_SHOPPING, 500_000L),      // 650k/500k = 130% (exceeded)
            budget(8, "2026-12", CAT_BILLS, 350_000L)          // 280k/350k = 80% (warning)
    );

    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final BudgetRepository budgetRepository;
    private final CurrentUserProvider currentUserProvider;
    private final Environment environment;
    private final boolean enabled;

    public DemoSeedService(
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            TransactionRepository transactionRepository,
            BudgetRepository budgetRepository,
            CurrentUserProvider currentUserProvider,
            Environment environment,
            @Value("${paisasync.demo-seed.enabled:false}") boolean enabled
    ) {
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.budgetRepository = budgetRepository;
        this.currentUserProvider = currentUserProvider;
        this.environment = environment;
        this.enabled = enabled;
    }

    @Transactional
    public DemoSeedResult seedDemoData() {
        enforceSafetyGuards();
        UUID userId = CurrentUserProvider.DEV_USER_ID;

        Set<UUID> usableDemoAccountIds = new HashSet<>();
        int accountsCreated = 0;
        int accountsSkipped = 0;

        for (AccountSpec spec : DEMO_ACCOUNTS) {
            String normalizedName = spec.name().toLowerCase(Locale.ROOT);
            Optional<AccountEntity> existingById = accountRepository.findById(spec.id());
            if (existingById.isPresent()) {
                AccountEntity existing = existingById.get();
                boolean matchesExpectedIdentity =
                        userId.equals(existing.getUserId())
                                && normalizedName.equals(existing.getNameNormalized())
                                && spec.type() == existing.getType();
                if (matchesExpectedIdentity) {
                    usableDemoAccountIds.add(spec.id());
                }
                accountsSkipped += 1;
                continue;
            }
            if (accountRepository.existsByUserIdAndNameNormalized(userId, normalizedName)) {
                accountsSkipped += 1;
                continue;
            }

            accountRepository.saveAndFlush(new AccountEntity(
                    spec.id(), userId, spec.name(), normalizedName, spec.type(), spec.openingBalancePaise()
            ));
            usableDemoAccountIds.add(spec.id());
            accountsCreated += 1;
        }

        int transactionsCreated = 0;
        int transactionsSkipped = 0;

        for (TxSpec spec : DEMO_TRANSACTIONS) {
            if (transactionRepository.existsById(spec.id()) || !referencesUsableDemoAccounts(spec, usableDemoAccountIds)) {
                transactionsSkipped += 1;
                continue;
            }
            if (spec.categoryId() != null && !isValidBuiltInCategory(spec.categoryId(), spec.classification())) {
                transactionsSkipped += 1;
                continue;
            }

            LegacyTransactionType legacyType = spec.classification().defaultLegacyType();
            transactionRepository.saveAndFlush(new TransactionEntity(
                    spec.id(),
                    userId,
                    spec.classification(),
                    legacyType,
                    spec.amountPaise(),
                    spec.merchant(),
                    spec.txDate(),
                    spec.categoryId(),
                    spec.accountId(),
                    spec.fromAccountId(),
                    spec.toAccountId(),
                    spec.description()
            ));
            transactionsCreated += 1;
        }

        int budgetsCreated = 0;
        int budgetsSkipped = 0;

        for (BudgetSpec spec : DEMO_BUDGETS) {
            if (budgetRepository.existsById(spec.id())
                    || budgetRepository.existsByUserIdAndMonthKeyAndCategoryId(userId, spec.monthKey(), spec.categoryId())
                    || !isValidBuiltInExpenseCategory(spec.categoryId())) {
                budgetsSkipped += 1;
                continue;
            }
            budgetRepository.saveAndFlush(new BudgetEntity(
                    spec.id(), userId, spec.monthKey(), spec.categoryId(), spec.limitPaise()
            ));
            budgetsCreated += 1;
        }

        boolean alreadySeeded = accountsCreated == 0 && transactionsCreated == 0 && budgetsCreated == 0;
        return new DemoSeedResult(
                true,
                userId,
                accountsCreated,
                accountsSkipped,
                transactionsCreated,
                transactionsSkipped,
                budgetsCreated,
                budgetsSkipped,
                alreadySeeded
        );
    }

    private void enforceSafetyGuards() {
        if (!enabled) {
            throw new DomainException(HttpStatus.NOT_FOUND, "demo-seed-disabled", "Not Found");
        }
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equalsIgnoreCase(profile) || "production".equalsIgnoreCase(profile)) {
                throw new DomainException(
                        HttpStatus.FORBIDDEN,
                        "demo-seed-forbidden",
                        "Demo seeding is forbidden in production profiles"
                );
            }
        }
        UUID currentUserId = currentUserProvider.getCurrentUserId();
        if (!CurrentUserProvider.DEV_USER_ID.equals(currentUserId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "demo-seed-forbidden",
                    "Demo seeding is restricted to the fixed development user"
            );
        }
    }

    private static boolean referencesUsableDemoAccounts(TxSpec spec, Set<UUID> usableDemoAccountIds) {
        if (spec.classification() == TransactionClassification.TRANSFER) {
            return spec.fromAccountId() != null
                    && spec.toAccountId() != null
                    && usableDemoAccountIds.contains(spec.fromAccountId())
                    && usableDemoAccountIds.contains(spec.toAccountId());
        }
        return spec.accountId() != null && usableDemoAccountIds.contains(spec.accountId());
    }

    private boolean isValidBuiltInCategory(UUID categoryId, TransactionClassification classification) {
        Optional<CategoryEntity> catOpt = categoryRepository.findById(categoryId);
        if (catOpt.isEmpty() || !catOpt.get().isBuiltIn()) {
            return false;
        }
        CategoryType expected = classification == TransactionClassification.INCOME
                ? CategoryType.income
                : CategoryType.expense;
        return catOpt.get().getType() == expected;
    }

    private boolean isValidBuiltInExpenseCategory(UUID categoryId) {
        Optional<CategoryEntity> catOpt = categoryRepository.findById(categoryId);
        return catOpt.isPresent() && catOpt.get().isBuiltIn() && catOpt.get().getType() == CategoryType.expense;
    }

    private static TxSpec tx(
            int index,
            TransactionClassification classification,
            long amountPaise,
            String merchant,
            String isoDate,
            UUID categoryId,
            UUID accountId,
            UUID fromAccountId,
            UUID toAccountId,
            String description
    ) {
        UUID id = UUID.fromString(String.format("40000000-0000-0000-0000-%012d", index));
        return new TxSpec(
                id,
                classification,
                amountPaise,
                merchant,
                LocalDate.parse(isoDate),
                categoryId,
                accountId,
                fromAccountId,
                toAccountId,
                description
        );
    }

    private static BudgetSpec budget(int index, String monthKey, UUID categoryId, long limitPaise) {
        UUID id = UUID.fromString(String.format("50000000-0000-0000-0000-%012d", index));
        return new BudgetSpec(id, monthKey, categoryId, limitPaise);
    }

    private record AccountSpec(UUID id, String name, AccountType type, long openingBalancePaise) {
    }

    private record TxSpec(
            UUID id,
            TransactionClassification classification,
            long amountPaise,
            String merchant,
            LocalDate txDate,
            UUID categoryId,
            UUID accountId,
            UUID fromAccountId,
            UUID toAccountId,
            String description
    ) {
    }

    private record BudgetSpec(UUID id, String monthKey, UUID categoryId, long limitPaise) {
    }
}
