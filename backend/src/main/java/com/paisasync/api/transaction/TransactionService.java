package com.paisasync.api.transaction;

import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Domain service for creating, querying, updating, and deleting user transactions. */
@Service
public class TransactionService {

    private static final int MAX_MERCHANT_LENGTH = 120;
    private static final int MAX_DESCRIPTION_LENGTH = 240;
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("txDate", "amountPaise", "merchant", "createdAt");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final CurrentUserProvider currentUserProvider;

    public TransactionService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            CurrentUserProvider currentUserProvider
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public PagedTransactionResponse listTransactions(
            TransactionClassification classification,
            UUID accountId,
            UUID categoryId,
            LocalDate fromDate,
            LocalDate toDate,
            String query,
            int page,
            int size,
            String sortParam
    ) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-parameter",
                    "Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE
            );
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-date-range",
                    "fromDate must not be after toDate"
            );
        }

        UUID userId = currentUserProvider.getCurrentUserId();
        Pageable pageable = PageRequest.of(page, size, parseSort(sortParam));
        Specification<TransactionEntity> spec = buildFilterSpecification(
                userId, classification, accountId, categoryId, fromDate, toDate, query
        );

        Page<TransactionEntity> result = transactionRepository.findAll(spec, pageable);
        List<TransactionResponse> items = result.getContent().stream()
                .map(TransactionService::toResponse)
                .toList();

        return new PagedTransactionResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.hasNext(),
                result.hasPrevious()
        );
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID transactionId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        TransactionEntity entity = findOwnedTransaction(transactionId, userId);
        return toResponse(entity);
    }

    @Transactional
    public TransactionResponse createTransaction(TransactionRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ValidatedTransaction validated = validateAndResolve(request, userId, null);

        TransactionEntity entity = new TransactionEntity(
                UUID.randomUUID(),
                userId,
                validated.classification(),
                validated.legacyType(),
                validated.amountPaise(),
                validated.merchant(),
                validated.txDate(),
                validated.categoryId(),
                validated.accountId(),
                validated.fromAccountId(),
                validated.toAccountId(),
                validated.description()
        );
        TransactionEntity saved = transactionRepository.saveAndFlush(entity);
        return toResponse(saved);
    }

    @Transactional
    public TransactionResponse updateTransaction(UUID transactionId, TransactionRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        TransactionEntity existing = findOwnedTransaction(transactionId, userId);

        ValidatedTransaction validated = validateAndResolve(request, userId, existing.getCategoryId());
        existing.updateDetails(
                validated.classification(),
                validated.legacyType(),
                validated.amountPaise(),
                validated.merchant(),
                validated.txDate(),
                validated.categoryId(),
                validated.accountId(),
                validated.fromAccountId(),
                validated.toAccountId(),
                validated.description()
        );

        TransactionEntity saved = transactionRepository.saveAndFlush(existing);
        return toResponse(saved);
    }

    @Transactional
    public void deleteTransaction(UUID transactionId) {
        UUID userId = currentUserProvider.getCurrentUserId();
        TransactionEntity existing = findOwnedTransaction(transactionId, userId);
        transactionRepository.delete(existing);
        transactionRepository.flush();
    }

    private TransactionEntity findOwnedTransaction(UUID transactionId, UUID userId) {
        return transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "transaction-not-found",
                        "Transaction not found"
                ));
    }

    private ValidatedTransaction validateAndResolve(
            TransactionRequest request,
            UUID userId,
            UUID existingCategoryId
    ) {
        ResolvedTypes types = resolveTypes(request.classification(), request.legacyType());
        TransactionClassification classification = types.classification();
        LegacyTransactionType legacyType = types.legacyType();

        long amountPaise = request.amountPaise();
        if (amountPaise <= 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-amount",
                    "Amount must be greater than zero"
            );
        }

        String description = normalizeDescription(request.description());

        if (classification == TransactionClassification.TRANSFER) {
            if (request.accountId() != null || request.categoryId() != null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "invalid-transaction-structure",
                        "TRANSFER transactions must not specify accountId or categoryId"
                );
            }
            if (request.fromAccountId() == null || request.toAccountId() == null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "missing-transfer-accounts",
                        "TRANSFER requires both fromAccountId and toAccountId"
                );
            }
            if (request.fromAccountId().equals(request.toAccountId())) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "same-account-transfer",
                        "Source and destination accounts must be distinct"
                );
            }

            AccountEntity fromAccount = findOwnedAccount(request.fromAccountId(), userId);
            AccountEntity toAccount = findOwnedAccount(request.toAccountId(), userId);
            String merchant = resolveTransferMerchant(request.merchant(), fromAccount, toAccount);

            return new ValidatedTransaction(
                    classification,
                    legacyType,
                    amountPaise,
                    merchant,
                    request.txDate(),
                    null,
                    null,
                    fromAccount.getId(),
                    toAccount.getId(),
                    description
            );
        }

        if (request.fromAccountId() != null || request.toAccountId() != null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-transaction-structure",
                    "fromAccountId and toAccountId are only allowed for TRANSFER transactions"
            );
        }
        if (request.accountId() == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "missing-account",
                    "accountId is required"
            );
        }

        AccountEntity account = findOwnedAccount(request.accountId(), userId);
        String merchant = normalizeRequiredMerchant(request.merchant());

        UUID categoryId = null;
        if (classification == TransactionClassification.LOAN_RECEIVED) {
            if (request.categoryId() != null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "invalid-transaction-structure",
                        "LOAN_RECEIVED transactions must not specify categoryId"
                );
            }
        } else {
            if (request.categoryId() == null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "missing-category",
                        "categoryId is required for " + classification + " transactions"
                );
            }
            CategoryEntity category = categoryRepository.findVisibleById(request.categoryId(), userId)
                    .orElseThrow(() -> new DomainException(
                            HttpStatus.NOT_FOUND,
                            "category-not-found",
                            "Category not found"
                    ));

            CategoryType requiredCategoryType = classification == TransactionClassification.INCOME
                    ? CategoryType.income
                    : CategoryType.expense;
            if (category.getType() != requiredCategoryType) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "category-type-mismatch",
                        classification + " transactions require a " + requiredCategoryType + " category"
                );
            }
            boolean preservingExistingArchived = existingCategoryId != null && category.getId().equals(existingCategoryId);
            if (category.isArchived() && !preservingExistingArchived) {
                throw new DomainException(
                        HttpStatus.CONFLICT,
                        "category-archived",
                        "Archived categories cannot be assigned to transactions"
                );
            }
            categoryId = category.getId();
        }

        return new ValidatedTransaction(
                classification,
                legacyType,
                amountPaise,
                merchant,
                request.txDate(),
                categoryId,
                account.getId(),
                null,
                null,
                description
        );
    }

    private AccountEntity findOwnedAccount(UUID accountId, UUID userId) {
        return accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "account-not-found",
                        "Account not found"
                ));
    }

    private static ResolvedTypes resolveTypes(
            TransactionClassification classification,
            LegacyTransactionType legacyType
    ) {
        if (classification == null && legacyType == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "missing-classification",
                    "Either classification or legacyType is required"
            );
        }
        if (classification == null) {
            return new ResolvedTypes(legacyType.defaultClassification(), legacyType);
        }
        LegacyTransactionType expectedLegacyType = classification.defaultLegacyType();
        if (legacyType != null && legacyType != expectedLegacyType) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "classification-legacy-type-mismatch",
                    "legacyType '" + legacyType + "' conflicts with classification '" + classification + "'"
            );
        }
        return new ResolvedTypes(classification, expectedLegacyType);
    }

    private static String normalizeRequiredMerchant(String rawMerchant) {
        String trimmed = rawMerchant == null ? "" : rawMerchant.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_MERCHANT_LENGTH) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-merchant",
                    "Merchant must be between 1 and " + MAX_MERCHANT_LENGTH + " characters"
            );
        }
        return trimmed;
    }

    private static String resolveTransferMerchant(
            String rawMerchant,
            AccountEntity fromAccount,
            AccountEntity toAccount
    ) {
        String trimmed = rawMerchant == null ? "" : rawMerchant.trim();
        if (trimmed.isEmpty()) {
            String generated = "Transfer: " + fromAccount.getName() + " \u2192 " + toAccount.getName();
            return generated.length() <= MAX_MERCHANT_LENGTH
                    ? generated
                    : generated.substring(0, MAX_MERCHANT_LENGTH);
        }
        if (trimmed.length() > MAX_MERCHANT_LENGTH) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-merchant",
                    "Merchant must be " + MAX_MERCHANT_LENGTH + " characters or fewer"
            );
        }
        return trimmed;
    }

    private static String normalizeDescription(String rawDescription) {
        if (rawDescription == null) {
            return null;
        }
        String trimmed = rawDescription.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-description",
                    "Description must be " + MAX_DESCRIPTION_LENGTH + " characters or fewer"
            );
        }
        return trimmed;
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.desc("txDate"), Sort.Order.desc("id"));
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-parameter", "Invalid sort parameter");
        }
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-parameter",
                    "Unsupported sort field: " + field
            );
        }
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2 && !parts[1].isBlank()) {
            String dir = parts[1].trim().toLowerCase(Locale.ROOT);
            if ("asc".equals(dir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equals(dir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "invalid-parameter",
                        "Unsupported sort direction: " + parts[1]
                );
            }
        }
        return Sort.by(new Sort.Order(direction, field), new Sort.Order(direction, "id"));
    }

    private static Specification<TransactionEntity> buildFilterSpecification(
            UUID userId,
            TransactionClassification classification,
            UUID accountId,
            UUID categoryId,
            LocalDate fromDate,
            LocalDate toDate,
            String query
    ) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));

            if (classification != null) {
                predicates.add(cb.equal(root.get("classification"), classification));
            }
            if (accountId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("accountId"), accountId),
                        cb.equal(root.get("fromAccountId"), accountId),
                        cb.equal(root.get("toAccountId"), accountId)
                ));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("txDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("txDate"), toDate));
            }
            if (query != null && !query.isBlank()) {
                String pattern = "%" + escapeLikePattern(query.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("merchant")), pattern, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern, '\\')
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLikePattern(String raw) {
        return raw
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static TransactionResponse toResponse(TransactionEntity entity) {
        return new TransactionResponse(
                entity.getId(),
                entity.getClassification(),
                entity.getLegacyType(),
                entity.getAmountPaise(),
                entity.getMerchant(),
                entity.getTxDate(),
                entity.getCategoryId(),
                entity.getAccountId(),
                entity.getFromAccountId(),
                entity.getToAccountId(),
                entity.getDescription(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private record ResolvedTypes(TransactionClassification classification, LegacyTransactionType legacyType) {
    }

    private record ValidatedTransaction(
            TransactionClassification classification,
            LegacyTransactionType legacyType,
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
}
