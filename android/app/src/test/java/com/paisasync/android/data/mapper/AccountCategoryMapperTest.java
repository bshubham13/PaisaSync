package com.paisasync.android.data.mapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.paisasync.android.data.remote.dto.AccountResponseDto;
import com.paisasync.android.data.remote.dto.CategoryResponseDto;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class AccountCategoryMapperTest {

    @Test
    public void mapsAccountDtoPreservingPaiseAndCount() {
        AccountResponseDto dto = new AccountResponseDto();
        dto.id = "11111111-1111-1111-1111-111111111111";
        dto.name = "HDFC Salary";
        dto.type = "bank";
        dto.openingBalancePaise = 1000000L;
        dto.balancePaise = 245050L;
        dto.transactionCount = 12L;

        Account account = AccountMapper.fromDto(dto);

        assertEquals(dto.id, account.getId());
        assertEquals("HDFC Salary", account.getName());
        assertEquals("bank", account.getType());
        assertEquals(1000000L, account.getOpeningBalancePaise());
        assertEquals(245050L, account.getBalancePaise());
        assertEquals(12L, account.getTransactionCount());
    }

    @Test
    public void mapsCategoryDtoAndEvaluatesCanDeleteGuard() {
        CategoryResponseDto builtInDto = new CategoryResponseDto();
        builtInDto.id = "22222222-2222-2222-2222-222222222221";
        builtInDto.code = "food_dining";
        builtInDto.name = "Food & Dining";
        builtInDto.type = "expense";
        builtInDto.isBuiltIn = true;
        builtInDto.isArchived = false;
        builtInDto.inUse = false;

        CategoryResponseDto customInUseDto = new CategoryResponseDto();
        customInUseDto.id = "22222222-2222-2222-2222-222222222222";
        customInUseDto.name = "Pet Care";
        customInUseDto.type = "expense";
        customInUseDto.isBuiltIn = false;
        customInUseDto.isArchived = false;
        customInUseDto.inUse = true;

        CategoryResponseDto customUnusedDto = new CategoryResponseDto();
        customUnusedDto.id = "22222222-2222-2222-2222-222222222223";
        customUnusedDto.name = "Hobbies";
        customUnusedDto.type = "expense";
        customUnusedDto.isBuiltIn = false;
        customUnusedDto.isArchived = false;
        customUnusedDto.inUse = false;

        Category builtIn = CategoryMapper.fromDto(builtInDto);
        Category customInUse = CategoryMapper.fromDto(customInUseDto);
        Category customUnused = CategoryMapper.fromDto(customUnusedDto);

        assertFalse(builtIn.canDelete());
        assertFalse(customInUse.canDelete());
        assertTrue(customUnused.canDelete());
    }

    @Test
    public void filterSelectableExcludesArchivedAndRespectsType() {
        Category activeExpense = new Category("1", "food", "Food", "expense", true, false, "utensils", "", false);
        Category archivedExpense = new Category("2", null, "Old", "expense", false, true, "banknote", "", true);
        Category activeIncome = new Category("3", "salary", "Salary", "income", true, false, "wallet", "", false);

        List<Category> selectableExpenses = CategoryMapper.filterSelectable(
                Arrays.asList(activeExpense, archivedExpense, activeIncome),
                "expense"
        );
        assertEquals(1, selectableExpenses.size());
        assertEquals("Food", selectableExpenses.get(0).getName());

        List<Category> allSelectable = CategoryMapper.filterSelectable(
                Arrays.asList(activeExpense, archivedExpense, activeIncome, null),
                null
        );
        assertEquals(2, allSelectable.size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void accountMapperRejectsNullDto() {
        AccountMapper.fromDto(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void accountMapperRejectsMissingRequiredFields() {
        AccountResponseDto dto = new AccountResponseDto();
        dto.id = "11111111-1111-1111-1111-111111111111";
        dto.name = " ";
        dto.type = "bank";
        AccountMapper.fromDto(dto);
    }

    @Test(expected = IllegalArgumentException.class)
    public void categoryMapperRejectsNullDto() {
        CategoryMapper.fromDto(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void categoryMapperRejectsMissingRequiredFields() {
        CategoryResponseDto dto = new CategoryResponseDto();
        dto.id = "22222222-2222-2222-2222-222222222221";
        dto.name = "Food";
        dto.type = null;
        CategoryMapper.fromDto(dto);
    }
}
