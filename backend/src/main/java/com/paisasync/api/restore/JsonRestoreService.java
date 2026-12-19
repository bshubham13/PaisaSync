package com.paisasync.api.restore;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.account.AccountType;
import com.paisasync.api.budget.BudgetEntity;
import com.paisasync.api.budget.BudgetRepository;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryStyling;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.restore.ImportPreviewTokenService.IssuedToken;
import com.paisasync.api.restore.ImportPreviewTokenService.VerifiedToken;
import com.paisasync.api.restore.JsonBackupParser.ParsedBackup;
import com.paisasync.api.restore.dto.ConflictAction;
import com.paisasync.api.restore.dto.JsonBackupPayload;
import com.paisasync.api.restore.dto.JsonBackupPayload.BackupAccount;
import com.paisasync.api.restore.dto.JsonBackupPayload.BackupBudget;
import com.paisasync.api.restore.dto.JsonBackupPayload.BackupCategory;
import com.paisasync.api.restore.dto.JsonBackupPayload.BackupTransaction;
import com.paisasync.api.restore.dto.JsonRestoreCommitRequest;
import com.paisasync.api.restore.dto.JsonRestoreCommitRequest.ConflictResolution;
import com.paisasync.api.restore.dto.JsonRestoreCommitResponse;
import com.paisasync.api.restore.dto.JsonRestoreCommitResponse.EntityCounts;
import com.paisasync.api.restore.dto.JsonRestorePreviewResponse;
import com.paisasync.api.restore.dto.JsonRestorePreviewResponse.PreviewSummary;
import com.paisasync.api.restore.dto.RestoreEntityType;
import com.paisasync.api.restore.dto.RestoreItemPreview;
import com.paisasync.api.restore.dto.RestoreItemStatus;
import com.paisasync.api.transaction.LegacyTransactionType;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import com.paisasync.api.user.UserRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/** Orchestrates read-only JSON backup preview and atomic all-or-nothing restore commit. */
@Service
public class JsonRestoreService {

    private static final String IMPORT_TYPE_JSON = "JSON_RESTORE";
    private static final int MAX_NAME_LEN = 40;
    private static final int MAX_MERCHANT_LEN = 120;
    private static final int MAX_DESC_LEN = 240;
    private static final Pattern MONTH_PATTERN = Pattern.compile("^[0-9]{4}-(0[1-9]|1[0-2])$");

    private final CurrentUserProvider currentUserProvider;
    private final JsonBackupParser backupParser;
    private final WorkspaceFingerprintService fingerprintService;
    private final ImportPreviewTokenService tokenService;
    private final ImportTokenReplayLookup tokenReplayLookup;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final BudgetRepository budgetRepository;
    private final ImportBatchRepository batchRepository;
    private final ImportPreviewTokenRepository tokenRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate serializableTxTemplate;

    public JsonRestoreService(
            CurrentUserProvider currentUserProvider,
            JsonBackupParser backupParser,
            WorkspaceFingerprintService fingerprintService,
            ImportPreviewTokenService tokenService,
            ImportTokenReplayLookup tokenReplayLookup,
            UserRepository userRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            TransactionRepository transactionRepository,
            BudgetRepository budgetRepository,
            ImportBatchRepository batchRepository,
            ImportPreviewTokenRepository tokenRepository,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.currentUserProvider = currentUserProvider;
        this.backupParser = backupParser;
        this.fingerprintService = fingerprintService;
        this.tokenService = tokenService;
        this.tokenReplayLookup = tokenReplayLookup;
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.budgetRepository = budgetRepository;
        this.batchRepository = batchRepository;
        this.tokenRepository = tokenRepository;
        this.objectMapper = objectMapper;
        this.serializableTxTemplate = new TransactionTemplate(transactionManager);
        this.serializableTxTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public JsonRestorePreviewResponse previewJsonRestore(MultipartFile file) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ParsedBackup parsed = backupParser.parse(file);
        String workspaceFingerprint = fingerprintService.computeFingerprint(userId);
        EvaluationResult eval = evaluatePlan(userId, parsed.payload(), Map.of());

        IssuedToken issued = tokenService.issue(userId, IMPORT_TYPE_JSON, parsed.fileSha256(), workspaceFingerprint);

        int total = eval.categories.size() + eval.accounts.size() + eval.transactions.size() + eval.budgets.size();
        int createCount = 0;
        int skipCount = 0;
        int conflictCount = 0;
        int invalidCount = 0;
        for (RestoreItemPreview item : eval.allItems()) {
            switch (item.status()) {
                case CREATE -> createCount++;
                case SKIP_IDENTICAL -> skipCount++;
                case CONFLICT -> conflictCount++;
                case INVALID -> invalidCount++;
            }
        }
        int validRecords = total - invalidCount;
        boolean canCommitDirectly = invalidCount == 0 && conflictCount == 0;

        return new JsonRestorePreviewResponse(
                issued.token(),
                issued.expiresAt(),
                parsed.fileSha256(),
                workspaceFingerprint,
                new PreviewSummary(total, validRecords, createCount, skipCount, conflictCount, invalidCount, canCommitDirectly),
                eval.categories,
                eval.accounts,
                eval.transactions,
                eval.budgets
        );
    }

    public JsonRestoreCommitResponse commitJsonRestore(MultipartFile file, JsonRestoreCommitRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ParsedBackup parsed = backupParser.parse(file);
        VerifiedToken verified = tokenService.verify(
                request.previewToken(), userId, IMPORT_TYPE_JSON, parsed.fileSha256());

        Optional<JsonRestoreCommitResponse> existing = tokenReplayLookup.findCommittedResponse(
                verified.tokenId(), userId, parsed.fileSha256());
        if (existing.isPresent()) {
            return existing.get();
        }

        try {
            return serializableTxTemplate.execute(status ->
                    executeCommitInTx(userId, parsed, verified, request.conflictResolutions()));
        } catch (DataIntegrityViolationException ex) {
            Optional<JsonRestoreCommitResponse> concurrentReplay = tokenReplayLookup.findCommittedResponse(
                    verified.tokenId(), userId, parsed.fileSha256());
            if (concurrentReplay.isPresent()) {
                return concurrentReplay.get();
            }
            throw ex;
        }
    }

    private JsonRestoreCommitResponse executeCommitInTx(
            UUID userId,
            ParsedBackup parsed,
            VerifiedToken verified,
            List<ConflictResolution> resolutionsList
    ) {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "user-not-found", "User not found"));

        Optional<JsonRestoreCommitResponse> replay = tokenReplayLookup.findCommittedResponse(
                verified.tokenId(), userId, parsed.fileSha256());
        if (replay.isPresent()) {
            return replay.get();
        }

        String actualFingerprint = fingerprintService.computeFingerprint(userId);
        if (!actualFingerprint.equals(verified.workspaceFingerprint())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "workspace-changed-since-preview",
                    "Workspace data changed since preview; please run preview again"
            );
        }

        Map<ResolutionKey, ConflictResolution> resolutionMap = indexResolutions(resolutionsList);
        EvaluationResult eval = evaluatePlan(userId, parsed.payload(), resolutionMap);

        for (RestoreItemPreview item : eval.allItems()) {
            if (item.status() == RestoreItemStatus.INVALID) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "invalid-backup-record",
                        item.entityType() + " " + item.incomingId() + " is invalid: " + String.join("; ", item.errors())
                );
            }
            if (item.status() == RestoreItemStatus.CONFLICT) {
                throw new DomainException(
                        HttpStatus.CONFLICT,
                        "unresolved-restore-conflict",
                        item.entityType() + " " + item.incomingId() + " has an unresolved conflict: " + item.reason()
                );
            }
        }

        if (!eval.categoriesToCreate.isEmpty()) {
            categoryRepository.saveAllAndFlush(eval.categoriesToCreate);
        }
        if (!eval.accountsToCreate.isEmpty()) {
            accountRepository.saveAllAndFlush(eval.accountsToCreate);
        }
        if (!eval.transactionsToCreate.isEmpty()) {
            transactionRepository.saveAllAndFlush(eval.transactionsToCreate);
        }
        if (!eval.budgetsToSave.isEmpty()) {
            budgetRepository.saveAllAndFlush(eval.budgetsToSave);
        }

        UUID batchId = UUID.randomUUID();
        EntityCounts created = new EntityCounts(
                eval.categoriesToCreate.size(),
                eval.accountsToCreate.size(),
                eval.transactionsToCreate.size(),
                eval.budgetsCreatedCount
        );
        EntityCounts skipped = new EntityCounts(
                eval.categoriesSkippedCount,
                eval.accountsSkippedCount,
                eval.transactionsSkippedCount,
                eval.budgetsSkippedCount
        );
        EntityCounts resolved = new EntityCounts(
                eval.categoriesResolvedCount,
                eval.accountsResolvedCount,
                eval.transactionsResolvedCount,
                eval.budgetsResolvedCount
        );

        int totalCreated = created.categories() + created.accounts() + created.transactions() + created.budgets();
        int totalSkipped = skipped.categories() + skipped.accounts() + skipped.transactions() + skipped.budgets();
        int totalResolved = resolved.categories() + resolved.accounts() + resolved.transactions() + resolved.budgets();

        ImportBatchEntity batch = new ImportBatchEntity(
                batchId,
                userId,
                IMPORT_TYPE_JSON,
                null,
                parsed.fileSha256(),
                actualFingerprint,
                "COMMITTED",
                totalCreated,
                totalSkipped,
                totalResolved
        );
        batchRepository.saveAndFlush(batch);

        JsonRestoreCommitResponse response = new JsonRestoreCommitResponse(
                batchId, parsed.fileSha256(), false, created, skipped, resolved);
        String responseJson = serializeResponse(response);

        ImportPreviewTokenEntity tokenEntity = new ImportPreviewTokenEntity(
                verified.tokenId(),
                userId,
                IMPORT_TYPE_JSON,
                parsed.fileSha256(),
                verified.workspaceFingerprint(),
                batchId,
                responseJson,
                verified.expiresAt()
        );
        tokenRepository.saveAndFlush(tokenEntity);
        return response;
    }

    private EvaluationResult evaluatePlan(
            UUID userId,
            JsonBackupPayload payload,
            Map<ResolutionKey, ConflictResolution> resolutions
    ) {
        EvaluationResult result = new EvaluationResult();

        // Load existing user-accessible records
        Map<UUID, CategoryEntity> existingBuiltInCats = new HashMap<>();
        Map<UUID, CategoryEntity> existingCustomCatsById = new HashMap<>();
        Map<String, CategoryEntity> existingCatsByKey = new HashMap<>();
        for (CategoryEntity c : categoryRepository.findVisibleCategories(userId, null, true)) {
            if (c.isBuiltIn()) {
                existingBuiltInCats.put(c.getId(), c);
            } else {
                existingCustomCatsById.put(c.getId(), c);
            }
            existingCatsByKey.put(catKey(c.getType(), c.getNameNormalized()), c);
        }

        Map<UUID, AccountEntity> existingAccountsById = new HashMap<>();
        Map<String, AccountEntity> existingAccountsByName = new HashMap<>();
        for (AccountEntity a : accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(userId)) {
            existingAccountsById.put(a.getId(), a);
            existingAccountsByName.put(a.getNameNormalized(), a);
        }

        Map<UUID, TransactionEntity> existingTxById = new HashMap<>();
        for (TransactionEntity t : transactionRepository.findAllByUserIdOrderByIdAsc(userId)) {
            existingTxById.put(t.getId(), t);
        }

        Map<UUID, BudgetEntity> existingBudgetsById = new HashMap<>();
        Map<String, BudgetEntity> existingBudgetsByMonthCat = new HashMap<>();
        for (BudgetEntity b : budgetRepository.findAllByUserIdOrderByMonthKeyDescCategoryIdAsc(userId)) {
            existingBudgetsById.put(b.getId(), b);
            existingBudgetsByMonthCat.put(b.getMonthKey() + "|" + b.getCategoryId(), b);
        }

        Map<UUID, CategoryEntity> effectiveCategories = new HashMap<>(existingBuiltInCats);
        effectiveCategories.putAll(existingCustomCatsById);
        Map<UUID, UUID> categoryRemap = new HashMap<>();
        Set<String> pendingCatKeys = new HashSet<>(existingCatsByKey.keySet());

        // 1. Categories
        Set<UUID> seenCatIds = new HashSet<>();
        if (payload.categories() != null) {
            for (BackupCategory bc : payload.categories()) {
                evaluateCategory(
                        userId, bc, seenCatIds, existingBuiltInCats, existingCustomCatsById, existingCatsByKey,
                        pendingCatKeys, effectiveCategories, categoryRemap, resolutions, result);
            }
        }

        // 2. Accounts
        Map<UUID, AccountEntity> effectiveAccounts = new HashMap<>(existingAccountsById);
        Map<UUID, UUID> accountRemap = new HashMap<>();
        Set<String> pendingAccNames = new HashSet<>(existingAccountsByName.keySet());
        Set<UUID> seenAccIds = new HashSet<>();
        if (payload.accounts() != null) {
            for (BackupAccount ba : payload.accounts()) {
                evaluateAccount(
                        userId, ba, seenAccIds, existingAccountsById, existingAccountsByName,
                        pendingAccNames, effectiveAccounts, accountRemap, resolutions, result);
            }
        }

        // 3. Transactions
        Set<UUID> seenTxIds = new HashSet<>();
        if (payload.transactions() != null) {
            for (BackupTransaction bt : payload.transactions()) {
                evaluateTransaction(
                        userId, bt, seenTxIds, existingTxById, effectiveAccounts, accountRemap,
                        effectiveCategories, categoryRemap, resolutions, result);
            }
        }

        // 4. Budgets
        Set<UUID> seenBudgetIds = new HashSet<>();
        Set<String> pendingBudgetKeys = new HashSet<>(existingBudgetsByMonthCat.keySet());
        if (payload.budgets() != null) {
            for (BackupBudget bb : payload.budgets()) {
                evaluateBudget(
                        userId, bb, seenBudgetIds, existingBudgetsById, existingBudgetsByMonthCat,
                        pendingBudgetKeys, effectiveCategories, categoryRemap, resolutions, result);
            }
        }

        return result;
    }

    private void evaluateCategory(
            UUID userId,
            BackupCategory bc,
            Set<UUID> seenIds,
            Map<UUID, CategoryEntity> existingBuiltInCats,
            Map<UUID, CategoryEntity> existingCustomCatsById,
            Map<String, CategoryEntity> existingCatsByKey,
            Set<String> pendingCatKeys,
            Map<UUID, CategoryEntity> effectiveCategories,
            Map<UUID, UUID> categoryRemap,
            Map<ResolutionKey, ConflictResolution> resolutions,
            EvaluationResult result
    ) {
        String rawId = bc.id();
        UUID id = parseUuid(rawId);
        List<String> errors = new ArrayList<>();
        if (id == null) {
            errors.add("Invalid category UUID");
        } else if (!seenIds.add(id)) {
            errors.add("Duplicate category UUID in backup");
        }
        String trimmedName = trimToNull(bc.name());
        if (trimmedName == null || trimmedName.length() > MAX_NAME_LEN) {
            errors.add("Category name must be 1..40 characters");
        }
        CategoryType type = parseCategoryType(bc.type());
        if (type == null) {
            errors.add("Category type must be 'expense' or 'income'");
        }
        if (!errors.isEmpty()) {
            result.categories.add(invalidItem(RestoreEntityType.CATEGORY, rawId, trimmedName, errors));
            return;
        }

        String normName = normalize(trimmedName);
        if (Boolean.TRUE.equals(bc.isBuiltIn())) {
            CategoryEntity builtIn = existingBuiltInCats.get(id);
            if (builtIn == null || builtIn.getType() != type
                    || (bc.code() != null && !bc.code().equals(builtIn.getCode()))) {
                result.categories.add(invalidItem(
                        RestoreEntityType.CATEGORY, rawId, trimmedName,
                        List.of("Built-in category does not match system catalog")));
                return;
            }
            result.categoriesSkippedCount++;
            result.categories.add(skipItem(RestoreEntityType.CATEGORY, rawId, trimmedName, id.toString()));
            return;
        }

        // Check foreign ownership / built-in UUID collision
        if (existingBuiltInCats.containsKey(id)) {
            result.categories.add(invalidItem(
                    RestoreEntityType.CATEGORY, rawId, trimmedName,
                    List.of("Category UUID collides with built-in category")));
            return;
        }
        CategoryEntity existingById = existingCustomCatsById.get(id);
        if (existingById == null && categoryRepository.existsById(id)) {
            result.categories.add(invalidItem(
                    RestoreEntityType.CATEGORY, rawId, trimmedName,
                    List.of("Category UUID is owned by another workspace")));
            return;
        }

        boolean archived = Boolean.TRUE.equals(bc.isArchived());
        String iconKey = trimToNull(bc.iconKey()) != null
                ? bc.iconKey().trim()
                : CategoryStyling.defaultIconKey(type);
        String accentClass = trimToNull(bc.accentClass()) != null
                ? bc.accentClass().trim()
                : CategoryStyling.defaultAccentClass(type);

        if (existingById != null) {
            boolean identical = existingById.getType() == type
                    && existingById.getNameNormalized().equals(normName)
                    && existingById.isArchived() == archived
                    && existingById.getIconKey().equals(iconKey)
                    && existingById.getAccentClass().equals(accentClass);
            if (identical) {
                result.categoriesSkippedCount++;
                result.categories.add(skipItem(RestoreEntityType.CATEGORY, rawId, trimmedName, id.toString()));
                return;
            }
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.CATEGORY, rawId));
            if (res != null) {
                if (res.action() != ConflictAction.SKIP) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "invalid-conflict-resolution",
                            "UUID collision on category " + rawId + " only supports SKIP");
                }
                result.categoriesSkippedCount++;
                result.categoriesResolvedCount++;
                result.categories.add(skipItem(RestoreEntityType.CATEGORY, rawId, trimmedName, id.toString()));
                return;
            }
            result.categories.add(new RestoreItemPreview(
                    RestoreEntityType.CATEGORY, rawId, trimmedName, RestoreItemStatus.CONFLICT,
                    existingById.getId().toString(),
                    "Category UUID already exists with different attributes (existing: '" + existingById.getName() + "')",
                    ConflictAction.SKIP, List.of(ConflictAction.SKIP), List.of()));
            return;
        }

        CategoryEntity byKey = existingCatsByKey.get(catKey(type, normName));
        if (byKey != null || pendingCatKeys.contains(catKey(type, normName))) {
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.CATEGORY, rawId));
            if (res != null) {
                if (res.action() == ConflictAction.SKIP) {
                    result.categoriesSkippedCount++;
                    result.categoriesResolvedCount++;
                    result.categories.add(skipItem(RestoreEntityType.CATEGORY, rawId, trimmedName,
                            byKey != null ? byKey.getId().toString() : null));
                    return;
                }
                if (res.action() == ConflictAction.MAP_TO_EXISTING) {
                    UUID targetId = res.targetExistingId() != null ? res.targetExistingId() : (byKey != null ? byKey.getId() : null);
                    CategoryEntity target = targetId != null ? effectiveCategories.get(targetId) : null;
                    if (target == null || target.getType() != type) {
                        throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                                "Invalid MAP_TO_EXISTING target category for " + rawId);
                    }
                    categoryRemap.put(id, target.getId());
                    result.categoriesResolvedCount++;
                    result.categories.add(skipItem(RestoreEntityType.CATEGORY, rawId, trimmedName, target.getId().toString()));
                    return;
                }
                if (res.action() == ConflictAction.RENAME_INCOMING) {
                    String newName = trimToNull(res.newName());
                    if (newName == null || newName.length() > MAX_NAME_LEN) {
                        throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                                "RENAME_INCOMING requires a valid name (1..40 chars)");
                    }
                    String newNorm = normalize(newName);
                    if (pendingCatKeys.contains(catKey(type, newNorm))) {
                        throw new DomainException(HttpStatus.CONFLICT, "duplicate-category-name",
                                "Renamed category '" + newName + "' still conflicts with an existing category");
                    }
                    CategoryEntity entity = new CategoryEntity(
                            id, userId, null, newName, newNorm, type, false, archived, iconKey, accentClass);
                    pendingCatKeys.add(catKey(type, newNorm));
                    effectiveCategories.put(id, entity);
                    result.categoriesToCreate.add(entity);
                    result.categoriesResolvedCount++;
                    result.categories.add(createItem(RestoreEntityType.CATEGORY, rawId, newName));
                    return;
                }
                throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                        "Unsupported action " + res.action() + " for category");
            }

            result.categories.add(new RestoreItemPreview(
                    RestoreEntityType.CATEGORY, rawId, trimmedName, RestoreItemStatus.CONFLICT,
                    byKey != null ? byKey.getId().toString() : null,
                    "A " + type.name() + " category named '" + trimmedName + "' already exists",
                    ConflictAction.MAP_TO_EXISTING,
                    List.of(ConflictAction.MAP_TO_EXISTING, ConflictAction.RENAME_INCOMING, ConflictAction.SKIP),
                    List.of()));
            return;
        }

        CategoryEntity entity = new CategoryEntity(
                id, userId, null, trimmedName, normName, type, false, archived, iconKey, accentClass);
        pendingCatKeys.add(catKey(type, normName));
        effectiveCategories.put(id, entity);
        result.categoriesToCreate.add(entity);
        result.categories.add(createItem(RestoreEntityType.CATEGORY, rawId, trimmedName));
    }

    private void evaluateAccount(
            UUID userId,
            BackupAccount ba,
            Set<UUID> seenIds,
            Map<UUID, AccountEntity> existingAccountsById,
            Map<String, AccountEntity> existingAccountsByName,
            Set<String> pendingAccNames,
            Map<UUID, AccountEntity> effectiveAccounts,
            Map<UUID, UUID> accountRemap,
            Map<ResolutionKey, ConflictResolution> resolutions,
            EvaluationResult result
    ) {
        String rawId = ba.id();
        UUID id = parseUuid(rawId);
        List<String> errors = new ArrayList<>();
        if (id == null) {
            errors.add("Invalid account UUID");
        } else if (!seenIds.add(id)) {
            errors.add("Duplicate account UUID in backup");
        }
        String trimmedName = trimToNull(ba.name());
        if (trimmedName == null || trimmedName.length() > MAX_NAME_LEN) {
            errors.add("Account name must be 1..40 characters");
        }
        AccountType type = parseAccountType(ba.type());
        if (type == null) {
            errors.add("Account type must be bank, savings, wallet, or cash");
        }
        if (ba.openingBalancePaise() == null || ba.openingBalancePaise() < 0) {
            errors.add("openingBalancePaise must be >= 0");
        }
        if (!errors.isEmpty()) {
            result.accounts.add(invalidItem(RestoreEntityType.ACCOUNT, rawId, trimmedName, errors));
            return;
        }

        String normName = normalize(trimmedName);
        AccountEntity existingById = existingAccountsById.get(id);
        if (existingById == null && accountRepository.existsById(id)) {
            result.accounts.add(invalidItem(
                    RestoreEntityType.ACCOUNT, rawId, trimmedName,
                    List.of("Account UUID is owned by another workspace")));
            return;
        }

        if (existingById != null) {
            boolean identical = existingById.getNameNormalized().equals(normName)
                    && existingById.getType() == type
                    && existingById.getOpeningBalancePaise() == ba.openingBalancePaise();
            if (identical) {
                result.accountsSkippedCount++;
                result.accounts.add(skipItem(RestoreEntityType.ACCOUNT, rawId, trimmedName, id.toString()));
                return;
            }
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.ACCOUNT, rawId));
            if (res != null) {
                if (res.action() != ConflictAction.SKIP) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                            "UUID collision on account " + rawId + " only supports SKIP");
                }
                result.accountsSkippedCount++;
                result.accountsResolvedCount++;
                result.accounts.add(skipItem(RestoreEntityType.ACCOUNT, rawId, trimmedName, id.toString()));
                return;
            }
            result.accounts.add(new RestoreItemPreview(
                    RestoreEntityType.ACCOUNT, rawId, trimmedName, RestoreItemStatus.CONFLICT,
                    existingById.getId().toString(),
                    "Account UUID already exists with different attributes (existing: '" + existingById.getName() + "')",
                    ConflictAction.SKIP, List.of(ConflictAction.SKIP), List.of()));
            return;
        }

        AccountEntity byName = existingAccountsByName.get(normName);
        if (byName != null || pendingAccNames.contains(normName)) {
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.ACCOUNT, rawId));
            if (res != null) {
                if (res.action() == ConflictAction.SKIP) {
                    result.accountsSkippedCount++;
                    result.accountsResolvedCount++;
                    result.accounts.add(skipItem(RestoreEntityType.ACCOUNT, rawId, trimmedName,
                            byName != null ? byName.getId().toString() : null));
                    return;
                }
                if (res.action() == ConflictAction.MAP_TO_EXISTING) {
                    UUID targetId = res.targetExistingId() != null ? res.targetExistingId() : (byName != null ? byName.getId() : null);
                    AccountEntity target = targetId != null ? effectiveAccounts.get(targetId) : null;
                    if (target == null) {
                        throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                                "Invalid MAP_TO_EXISTING target account for " + rawId);
                    }
                    accountRemap.put(id, target.getId());
                    result.accountsResolvedCount++;
                    result.accounts.add(skipItem(RestoreEntityType.ACCOUNT, rawId, trimmedName, target.getId().toString()));
                    return;
                }
                if (res.action() == ConflictAction.RENAME_INCOMING) {
                    String newName = trimToNull(res.newName());
                    if (newName == null || newName.length() > MAX_NAME_LEN) {
                        throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                                "RENAME_INCOMING requires a valid name (1..40 chars)");
                    }
                    String newNorm = normalize(newName);
                    if (pendingAccNames.contains(newNorm)) {
                        throw new DomainException(HttpStatus.CONFLICT, "duplicate-account-name",
                                "Renamed account '" + newName + "' still conflicts with an existing account");
                    }
                    AccountEntity entity = new AccountEntity(
                            id, userId, newName, newNorm, type, ba.openingBalancePaise());
                    pendingAccNames.add(newNorm);
                    effectiveAccounts.put(id, entity);
                    result.accountsToCreate.add(entity);
                    result.accountsResolvedCount++;
                    result.accounts.add(createItem(RestoreEntityType.ACCOUNT, rawId, newName));
                    return;
                }
                throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                        "Unsupported action " + res.action() + " for account");
            }

            result.accounts.add(new RestoreItemPreview(
                    RestoreEntityType.ACCOUNT, rawId, trimmedName, RestoreItemStatus.CONFLICT,
                    byName != null ? byName.getId().toString() : null,
                    "An account named '" + trimmedName + "' already exists",
                    ConflictAction.MAP_TO_EXISTING,
                    List.of(ConflictAction.MAP_TO_EXISTING, ConflictAction.RENAME_INCOMING, ConflictAction.SKIP),
                    List.of()));
            return;
        }

        AccountEntity entity = new AccountEntity(
                id, userId, trimmedName, normName, type, ba.openingBalancePaise());
        pendingAccNames.add(normName);
        effectiveAccounts.put(id, entity);
        result.accountsToCreate.add(entity);
        result.accounts.add(createItem(RestoreEntityType.ACCOUNT, rawId, trimmedName));
    }

    private void evaluateTransaction(
            UUID userId,
            BackupTransaction bt,
            Set<UUID> seenIds,
            Map<UUID, TransactionEntity> existingTxById,
            Map<UUID, AccountEntity> effectiveAccounts,
            Map<UUID, UUID> accountRemap,
            Map<UUID, CategoryEntity> effectiveCategories,
            Map<UUID, UUID> categoryRemap,
            Map<ResolutionKey, ConflictResolution> resolutions,
            EvaluationResult result
    ) {
        String rawId = bt.id();
        UUID id = parseUuid(rawId);
        List<String> errors = new ArrayList<>();
        if (id == null) {
            errors.add("Invalid transaction UUID");
        } else if (!seenIds.add(id)) {
            errors.add("Duplicate transaction UUID in backup");
        }
        LocalDate txDate = parseDate(bt.txDate());
        if (txDate == null) {
            errors.add("Invalid txDate (expected YYYY-MM-DD)");
        }
        TransactionClassification classification = parseClassification(bt.classification());
        if (classification == null) {
            errors.add("Invalid classification");
        }
        if (bt.amountPaise() == null || bt.amountPaise() <= 0) {
            errors.add("amountPaise must be > 0");
        }
        String merchant = trimToNull(bt.merchant());
        if (merchant == null || merchant.length() > MAX_MERCHANT_LEN) {
            errors.add("merchant must be 1..120 characters");
        }
        String desc = trimToNull(bt.description());
        if (desc != null && desc.length() > MAX_DESC_LEN) {
            errors.add("description must be <= 240 characters");
        }

        LegacyTransactionType expectedLegacy = classification != null ? classification.defaultLegacyType() : null;
        if (bt.legacyType() != null && expectedLegacy != null
                && !expectedLegacy.name().equalsIgnoreCase(bt.legacyType().trim())) {
            errors.add("legacyType does not match classification " + classification);
        }

        UUID rawAccId = parseOptionalUuid(bt.accountId(), "accountId", errors);
        UUID rawFromId = parseOptionalUuid(bt.fromAccountId(), "fromAccountId", errors);
        UUID rawToId = parseOptionalUuid(bt.toAccountId(), "toAccountId", errors);
        UUID rawCatId = parseOptionalUuid(bt.categoryId(), "categoryId", errors);

        UUID resolvedAccId = rawAccId != null ? accountRemap.getOrDefault(rawAccId, rawAccId) : null;
        UUID resolvedFromId = rawFromId != null ? accountRemap.getOrDefault(rawFromId, rawFromId) : null;
        UUID resolvedToId = rawToId != null ? accountRemap.getOrDefault(rawToId, rawToId) : null;
        UUID resolvedCatId = rawCatId != null ? categoryRemap.getOrDefault(rawCatId, rawCatId) : null;

        if (classification != null) {
            validateTransactionStructure(
                    classification, resolvedAccId, resolvedFromId, resolvedToId, resolvedCatId,
                    effectiveAccounts, effectiveCategories, errors);
        }

        if (!errors.isEmpty()) {
            result.transactions.add(invalidItem(RestoreEntityType.TRANSACTION, rawId, merchant, errors));
            return;
        }

        TransactionEntity existingById = existingTxById.get(id);
        if (existingById == null && transactionRepository.existsById(id)) {
            result.transactions.add(invalidItem(
                    RestoreEntityType.TRANSACTION, rawId, merchant,
                    List.of("Transaction UUID is owned by another workspace")));
            return;
        }

        if (existingById != null) {
            boolean identical = existingById.getClassification() == classification
                    && existingById.getLegacyType() == expectedLegacy
                    && existingById.getAmountPaise() == bt.amountPaise()
                    && existingById.getMerchant().equals(merchant)
                    && existingById.getTxDate().equals(txDate)
                    && Objects.equals(existingById.getCategoryId(), resolvedCatId)
                    && Objects.equals(existingById.getAccountId(), resolvedAccId)
                    && Objects.equals(existingById.getFromAccountId(), resolvedFromId)
                    && Objects.equals(existingById.getToAccountId(), resolvedToId)
                    && Objects.equals(existingById.getDescription(), desc);
            if (identical) {
                result.transactionsSkippedCount++;
                result.transactions.add(skipItem(RestoreEntityType.TRANSACTION, rawId, merchant, id.toString()));
                return;
            }
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.TRANSACTION, rawId));
            if (res != null) {
                if (res.action() != ConflictAction.SKIP) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                            "Transaction UUID collision only supports SKIP");
                }
                result.transactionsSkippedCount++;
                result.transactionsResolvedCount++;
                result.transactions.add(skipItem(RestoreEntityType.TRANSACTION, rawId, merchant, id.toString()));
                return;
            }
            result.transactions.add(new RestoreItemPreview(
                    RestoreEntityType.TRANSACTION, rawId, merchant, RestoreItemStatus.CONFLICT,
                    existingById.getId().toString(),
                    "Transaction UUID already exists with different attributes",
                    ConflictAction.SKIP, List.of(ConflictAction.SKIP), List.of()));
            return;
        }

        TransactionEntity entity = new TransactionEntity(
                id, userId, classification, expectedLegacy, bt.amountPaise(),
                merchant, txDate, resolvedCatId, resolvedAccId, resolvedFromId, resolvedToId, desc);
        result.transactionsToCreate.add(entity);
        result.transactions.add(createItem(RestoreEntityType.TRANSACTION, rawId, merchant));
    }

    private void evaluateBudget(
            UUID userId,
            BackupBudget bb,
            Set<UUID> seenIds,
            Map<UUID, BudgetEntity> existingBudgetsById,
            Map<String, BudgetEntity> existingBudgetsByMonthCat,
            Set<String> pendingBudgetKeys,
            Map<UUID, CategoryEntity> effectiveCategories,
            Map<UUID, UUID> categoryRemap,
            Map<ResolutionKey, ConflictResolution> resolutions,
            EvaluationResult result
    ) {
        String rawId = bb.id();
        UUID id = parseUuid(rawId);
        List<String> errors = new ArrayList<>();
        if (id == null) {
            errors.add("Invalid budget UUID");
        } else if (!seenIds.add(id)) {
            errors.add("Duplicate budget UUID in backup");
        }
        String month = trimToNull(bb.month());
        if (month == null || !MONTH_PATTERN.matcher(month).matches()) {
            errors.add("Invalid month (expected YYYY-MM)");
        }
        if (bb.limitPaise() == null || bb.limitPaise() <= 0) {
            errors.add("limitPaise must be > 0");
        }
        UUID rawCatId = parseOptionalUuid(bb.categoryId(), "categoryId", errors);
        UUID resolvedCatId = rawCatId != null ? categoryRemap.getOrDefault(rawCatId, rawCatId) : null;
        CategoryEntity cat = resolvedCatId != null ? effectiveCategories.get(resolvedCatId) : null;
        if (cat == null) {
            errors.add("Referenced budget category does not exist");
        } else if (cat.getType() != CategoryType.expense) {
            errors.add("Budgets only support expense categories");
        }
        String label = (month != null ? month : "?") + " · " + (cat != null ? cat.getName() : bb.categoryName());
        if (!errors.isEmpty()) {
            result.budgets.add(invalidItem(RestoreEntityType.BUDGET, rawId, label, errors));
            return;
        }

        BudgetEntity existingById = existingBudgetsById.get(id);
        if (existingById == null && budgetRepository.existsById(id)) {
            result.budgets.add(invalidItem(
                    RestoreEntityType.BUDGET, rawId, label,
                    List.of("Budget UUID is owned by another workspace")));
            return;
        }

        if (existingById != null) {
            boolean identical = existingById.getMonthKey().equals(month)
                    && existingById.getCategoryId().equals(resolvedCatId)
                    && existingById.getLimitPaise() == bb.limitPaise();
            if (identical) {
                result.budgetsSkippedCount++;
                result.budgets.add(skipItem(RestoreEntityType.BUDGET, rawId, label, id.toString()));
                return;
            }
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.BUDGET, rawId));
            if (res != null) {
                if (res.action() != ConflictAction.SKIP) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                            "Budget UUID collision only supports SKIP");
                }
                result.budgetsSkippedCount++;
                result.budgetsResolvedCount++;
                result.budgets.add(skipItem(RestoreEntityType.BUDGET, rawId, label, id.toString()));
                return;
            }
            result.budgets.add(new RestoreItemPreview(
                    RestoreEntityType.BUDGET, rawId, label, RestoreItemStatus.CONFLICT,
                    existingById.getId().toString(),
                    "Budget UUID already exists with different month/category/limit",
                    ConflictAction.SKIP, List.of(ConflictAction.SKIP), List.of()));
            return;
        }

        String monthCatKey = month + "|" + resolvedCatId;
        BudgetEntity byMonthCat = existingBudgetsByMonthCat.get(monthCatKey);
        if (byMonthCat != null || pendingBudgetKeys.contains(monthCatKey)) {
            ConflictResolution res = resolutions.get(new ResolutionKey(RestoreEntityType.BUDGET, rawId));
            if (res != null) {
                if (res.action() == ConflictAction.SKIP) {
                    result.budgetsSkippedCount++;
                    result.budgetsResolvedCount++;
                    result.budgets.add(skipItem(RestoreEntityType.BUDGET, rawId, label,
                            byMonthCat != null ? byMonthCat.getId().toString() : null));
                    return;
                }
                if (res.action() == ConflictAction.REPLACE_LIMIT && byMonthCat != null) {
                    byMonthCat.updateDetails(month, resolvedCatId, bb.limitPaise());
                    result.budgetsToSave.add(byMonthCat);
                    result.budgetsResolvedCount++;
                    result.budgets.add(skipItem(RestoreEntityType.BUDGET, rawId, label, byMonthCat.getId().toString()));
                    return;
                }
                throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-conflict-resolution",
                        "Unsupported budget conflict action " + res.action());
            }
            result.budgets.add(new RestoreItemPreview(
                    RestoreEntityType.BUDGET, rawId, label, RestoreItemStatus.CONFLICT,
                    byMonthCat != null ? byMonthCat.getId().toString() : null,
                    "A budget for this month and category already exists",
                    ConflictAction.SKIP,
                    List.of(ConflictAction.SKIP, ConflictAction.REPLACE_LIMIT),
                    List.of()));
            return;
        }

        BudgetEntity entity = new BudgetEntity(id, userId, month, resolvedCatId, bb.limitPaise());
        pendingBudgetKeys.add(monthCatKey);
        result.budgetsToSave.add(entity);
        result.budgetsCreatedCount++;
        result.budgets.add(createItem(RestoreEntityType.BUDGET, rawId, label));
    }

    private static void validateTransactionStructure(
            TransactionClassification classification,
            UUID accountId,
            UUID fromAccountId,
            UUID toAccountId,
            UUID categoryId,
            Map<UUID, AccountEntity> effectiveAccounts,
            Map<UUID, CategoryEntity> effectiveCategories,
            List<String> errors
    ) {
        switch (classification) {
            case EXPENSE, INCOME -> {
                if (accountId == null || !effectiveAccounts.containsKey(accountId)) {
                    errors.add("Valid accountId is required for " + classification);
                }
                if (fromAccountId != null || toAccountId != null) {
                    errors.add("fromAccountId and toAccountId must be null for " + classification);
                }
                CategoryEntity cat = categoryId != null ? effectiveCategories.get(categoryId) : null;
                if (cat == null) {
                    errors.add("Valid categoryId is required for " + classification);
                } else if (classification == TransactionClassification.EXPENSE && cat.getType() != CategoryType.expense) {
                    errors.add("EXPENSE requires an expense category");
                } else if (classification == TransactionClassification.INCOME && cat.getType() != CategoryType.income) {
                    errors.add("INCOME requires an income category");
                }
            }
            case TRANSFER -> {
                if (accountId != null || categoryId != null) {
                    errors.add("accountId and categoryId must be null for TRANSFER");
                }
                if (fromAccountId == null || !effectiveAccounts.containsKey(fromAccountId)) {
                    errors.add("Valid fromAccountId is required for TRANSFER");
                }
                if (toAccountId == null || !effectiveAccounts.containsKey(toAccountId)) {
                    errors.add("Valid toAccountId is required for TRANSFER");
                }
                if (fromAccountId != null && fromAccountId.equals(toAccountId)) {
                    errors.add("fromAccountId and toAccountId must be distinct for TRANSFER");
                }
            }
            case LOAN_RECEIVED -> {
                if (accountId == null || !effectiveAccounts.containsKey(accountId)) {
                    errors.add("Valid accountId is required for LOAN_RECEIVED");
                }
                if (categoryId != null || fromAccountId != null || toAccountId != null) {
                    errors.add("categoryId, fromAccountId, and toAccountId must be null for LOAN_RECEIVED");
                }
            }
        }
    }

    private String serializeResponse(JsonRestoreCommitResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize commit response", ex);
        }
    }

    private static Map<ResolutionKey, ConflictResolution> indexResolutions(List<ConflictResolution> list) {
        Map<ResolutionKey, ConflictResolution> map = new HashMap<>();
        if (list != null) {
            for (ConflictResolution r : list) {
                map.put(new ResolutionKey(r.entityType(), r.incomingId().trim()), r);
            }
        }
        return map;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UUID parseOptionalUuid(String raw, String field, List<String> errors) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        UUID parsed = parseUuid(raw);
        if (parsed == null) {
            errors.add("Invalid UUID for " + field);
        }
        return parsed;
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static CategoryType parseCategoryType(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return CategoryType.valueOf(raw.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static AccountType parseAccountType(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return AccountType.valueOf(raw.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static TransactionClassification parseClassification(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return TransactionClassification.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String normalize(String s) {
        return s.trim().toLowerCase(Locale.ROOT);
    }

    private static String catKey(CategoryType type, String normName) {
        return type.name() + "|" + normName;
    }

    private static RestoreItemPreview createItem(RestoreEntityType type, String id, String label) {
        return new RestoreItemPreview(type, id, label, RestoreItemStatus.CREATE, null, null, null, List.of(), List.of());
    }

    private static RestoreItemPreview skipItem(RestoreEntityType type, String id, String label, String existingId) {
        return new RestoreItemPreview(type, id, label, RestoreItemStatus.SKIP_IDENTICAL, existingId,
                "Identical record already exists", ConflictAction.SKIP, List.of(ConflictAction.SKIP), List.of());
    }

    private static RestoreItemPreview invalidItem(RestoreEntityType type, String id, String label, List<String> errors) {
        return new RestoreItemPreview(type, id, label, RestoreItemStatus.INVALID, null,
                String.join("; ", errors), null, List.of(), errors);
    }

    private record ResolutionKey(RestoreEntityType type, String incomingId) {
    }

    private static final class EvaluationResult {
        final List<RestoreItemPreview> categories = new ArrayList<>();
        final List<RestoreItemPreview> accounts = new ArrayList<>();
        final List<RestoreItemPreview> transactions = new ArrayList<>();
        final List<RestoreItemPreview> budgets = new ArrayList<>();

        final List<CategoryEntity> categoriesToCreate = new ArrayList<>();
        final List<AccountEntity> accountsToCreate = new ArrayList<>();
        final List<TransactionEntity> transactionsToCreate = new ArrayList<>();
        final List<BudgetEntity> budgetsToSave = new ArrayList<>();

        int categoriesSkippedCount;
        int accountsSkippedCount;
        int transactionsSkippedCount;
        int budgetsSkippedCount;
        int budgetsCreatedCount;

        int categoriesResolvedCount;
        int accountsResolvedCount;
        int transactionsResolvedCount;
        int budgetsResolvedCount;

        List<RestoreItemPreview> allItems() {
            List<RestoreItemPreview> all = new ArrayList<>(
                    categories.size() + accounts.size() + transactions.size() + budgets.size());
            all.addAll(categories);
            all.addAll(accounts);
            all.addAll(transactions);
            all.addAll(budgets);
            return all;
        }
    }
}
