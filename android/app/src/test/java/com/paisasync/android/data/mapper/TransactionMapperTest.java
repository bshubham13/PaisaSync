package com.paisasync.android.data.mapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.paisasync.android.data.remote.dto.PagedTransactionResponseDto;
import com.paisasync.android.data.remote.dto.TransactionRequestDto;
import com.paisasync.android.data.remote.dto.TransactionResponseDto;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class TransactionMapperTest {

    @Test
    public void defaultLegacyTypeMatchesBackendContract() {
        assertEquals("debit", Transaction.defaultLegacyTypeFor(Transaction.EXPENSE));
        assertEquals("debit", Transaction.defaultLegacyTypeFor(Transaction.TRANSFER));
        assertEquals("credit", Transaction.defaultLegacyTypeFor(Transaction.INCOME));
        assertEquals("credit", Transaction.defaultLegacyTypeFor(Transaction.LOAN_RECEIVED));
    }

    @Test
    public void mapsAllFourClassificationsPreservingPaiseAndSemantics() {
        TransactionResponseDto expense = dto("1", Transaction.EXPENSE, "debit", 12550L, "Swiggy", "cat-1", "acc-1", null, null);
        TransactionResponseDto income = dto("2", Transaction.INCOME, "credit", 500000L, "Salary", "cat-2", "acc-1", null, null);
        TransactionResponseDto transfer = dto("3", Transaction.TRANSFER, "debit", 20000L, "Move", null, null, "acc-1", "acc-2");
        TransactionResponseDto loan = dto("4", Transaction.LOAN_RECEIVED, "credit", 100000L, "Friend", null, "acc-2", null, null);

        Transaction mappedExpense = TransactionMapper.fromDto(expense);
        Transaction mappedIncome = TransactionMapper.fromDto(income);
        Transaction mappedTransfer = TransactionMapper.fromDto(transfer);
        Transaction mappedLoan = TransactionMapper.fromDto(loan);

        assertEquals(12550L, mappedExpense.getAmountPaise());
        assertEquals(Transaction.EXPENSE, mappedExpense.getClassification());

        assertTrue(mappedIncome.isIncome());
        assertEquals(500000L, mappedIncome.getAmountPaise());

        assertTrue(mappedTransfer.isTransfer());
        assertNull(mappedTransfer.getAccountId());
        assertNull(mappedTransfer.getCategoryId());
        assertEquals("acc-1", mappedTransfer.getFromAccountId());
        assertEquals("acc-2", mappedTransfer.getToAccountId());

        assertTrue(mappedLoan.isLoanReceived());
        assertFalse(mappedLoan.isIncome());
        assertNull(mappedLoan.getCategoryId());
        assertEquals("credit", mappedLoan.getLegacyType());
    }

    @Test
    public void buildsTransferAndLoanRequestsMatchingBackendRules() {
        TransactionRequestDto transferReq = TransactionMapper.toRequestDto(
                Transaction.TRANSFER, 25000L, " ", "2026-12-01",
                "ignored-cat", "ignored-acc", "from-1", "to-2", "Savings move"
        );
        assertEquals(Transaction.TRANSFER, transferReq.classification);
        assertEquals("debit", transferReq.legacyType);
        assertNull(transferReq.categoryId);
        assertNull(transferReq.accountId);
        assertNull(transferReq.merchant);
        assertEquals("from-1", transferReq.fromAccountId);
        assertEquals("to-2", transferReq.toAccountId);

        TransactionRequestDto loanReq = TransactionMapper.toRequestDto(
                Transaction.LOAN_RECEIVED, 90000L, "Family Loan", "2026-12-02",
                "ignored-cat", "acc-1", "ignored-from", "ignored-to", ""
        );
        assertEquals(Transaction.LOAN_RECEIVED, loanReq.classification);
        assertEquals("credit", loanReq.legacyType);
        assertNull(loanReq.categoryId);
        assertEquals("acc-1", loanReq.accountId);
        assertNull(loanReq.fromAccountId);
        assertNull(loanReq.toAccountId);
        assertNull(loanReq.description);
    }

    @Test
    public void mapsPagedResponseMetadata() {
        PagedTransactionResponseDto pageDto = new PagedTransactionResponseDto();
        pageDto.items = Arrays.asList(
                dto("1", Transaction.EXPENSE, "debit", 100L, "Tea", "cat-1", "acc-1", null, null)
        );
        pageDto.page = 1;
        pageDto.size = 20;
        pageDto.totalElements = 21L;
        pageDto.totalPages = 2;
        pageDto.hasNext = false;
        pageDto.hasPrevious = true;

        TransactionPage page = TransactionMapper.fromPageDto(pageDto);
        assertEquals(1, page.getItems().size());
        assertEquals(1, page.getPage());
        assertEquals(21L, page.getTotalElements());
        assertEquals(2, page.getTotalPages());
        assertFalse(page.isHasNext());
        assertTrue(page.isHasPrevious());
    }

    @Test
    public void archivedCategoryHiddenForNewButPreservedForHistoricalEdit() {
        Category active = new Category("c1", "food", "Food", "expense", true, false, "utensils", "", false);
        Category archived = new Category("c2", null, "Old", "expense", false, true, "banknote", "", true);
        Category income = new Category("c3", "salary", "Salary", "income", true, false, "wallet", "", false);
        List<Category> all = Arrays.asList(active, archived, income);

        List<Category> forNewExpense = TransactionMapper.selectableCategoriesForForm(all, "expense", null);
        assertEquals(1, forNewExpense.size());
        assertEquals("c1", forNewExpense.get(0).getId());

        List<Category> forEditingArchived = TransactionMapper.selectableCategoriesForForm(all, "expense", "c2");
        assertEquals(2, forEditingArchived.size());
        assertTrue(forEditingArchived.stream().anyMatch(c -> "c2".equals(c.getId())));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveAmount() {
        TransactionMapper.fromDto(
                dto("1", Transaction.EXPENSE, "debit", 0L, "Zero", "cat-1", "acc-1", null, null)
        );
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMismatchedLegacyType() {
        TransactionMapper.fromDto(
                dto("1", Transaction.LOAN_RECEIVED, "debit", 5000L, "Loan", null, "acc-1", null, null)
        );
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullDto() {
        TransactionMapper.fromDto(null);
    }

    private static TransactionResponseDto dto(
            String id,
            String classification,
            String legacyType,
            long amountPaise,
            String merchant,
            String categoryId,
            String accountId,
            String fromAccountId,
            String toAccountId
    ) {
        TransactionResponseDto dto = new TransactionResponseDto();
        dto.id = id;
        dto.classification = classification;
        dto.legacyType = legacyType;
        dto.amountPaise = amountPaise;
        dto.merchant = merchant;
        dto.txDate = "2026-12-01";
        dto.categoryId = categoryId;
        dto.accountId = accountId;
        dto.fromAccountId = fromAccountId;
        dto.toAccountId = toAccountId;
        return dto;
    }
}
