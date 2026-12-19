package com.paisasync.api.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.csv.CategorySuggestionEngine.Suggestion;
import com.paisasync.api.csv.ParsedCsvStatement.Direction;
import com.paisasync.api.transaction.TransactionClassification;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CategorySuggestionEngineTest {

    private final CategorySuggestionEngine engine = new CategorySuggestionEngine();

    @Test
    void mapsEveryExpenseKeywordRuleCaseInsensitively() {
        assertExpense("Swiggy", "UPI/DR/SWIGGY", "food_dining");
        assertExpense("ZOMATO", "zomato order", "food_dining");
        assertExpense("Blinkit", "blinkit groceries", "groceries");
        assertExpense("Zepto", "BigBasket / Zepto", "groceries");
        assertExpense("Uber", "uber trip", "transport");
        assertExpense("IRCTC", "metro / rapido", "transport");
        assertExpense("IOCL", "petrol pump bpcl hpcl", "fuel");
        assertExpense("Amazon", "amazon.in order", "shopping");
        assertExpense("Flipkart", "myntra shopping", "shopping");
        assertExpense("Airtel", "jio broadband electricity", "bills_utilities");
        assertExpense("Netflix", "spotify subscription", "subscriptions");
        assertExpense("Amazon Prime", "amazon prime membership", "subscriptions");
        assertExpense("Apollo", "pharmeasy hospital", "health_medical");
        assertExpense("Local Corner Shop", "misc cash payment", "other");
    }

    @Test
    void mapsEveryIncomeKeywordRuleAndNeverClassifiesTransferOrLoan() {
        assertIncome("Acme Corp", "monthly salary credit", "salary");
        assertIncome("Payroll", "payroll deposit", "salary");
        assertIncome("HDFC Bank", "quarterly interest paid", "interest");
        assertIncome("Amazon", "order refund", "refund");
        assertIncome("Flipkart", "reversal txn", "refund");
        assertIncome("Axis", "credit card cashback reward", "rewards_cashback");
        assertIncome("Employer", "travel reimbursement", "reimbursement");
        assertIncome("Friend", "misc receipt", "other_income");
    }

    @Test
    void avoidsKeywordFalsePositives() {
        assertExpense("Chocolate Factory", "dark chocolate bar", "other");
        assertExpense("Biotechnology Labs", "conference fee", "other");
        assertExpense("Metropolis", "book store", "other");
        assertExpense("Paint Primer", "hardware store", "other");
    }

    @Test
    void resolvesOnlyActiveNonArchivedBuiltInCategoryIds() {
        UUID foodId = UUID.fromString("10000000-0000-0000-0000-000000000004");
        UUID otherExpenseId = UUID.fromString("10000000-0000-0000-0000-000000000018");
        UUID salaryId = UUID.fromString("20000000-0000-0000-0000-000000000001");

        CategoryEntity archivedFood = new CategoryEntity(
                foodId, null, "food_dining", "Food & Dining", "food & dining",
                CategoryType.expense, true, true, "utensils", "bg-accent/10 text-accent"
        );
        CategoryEntity activeOther = new CategoryEntity(
                otherExpenseId, null, "other", "Other", "other",
                CategoryType.expense, true, false, "banknote", "bg-muted/15 text-muted"
        );
        CategoryEntity activeSalary = new CategoryEntity(
                salaryId, null, "salary", "Salary", "salary",
                CategoryType.income, true, false, "briefcase", "bg-pos/10 text-pos"
        );

        Suggestion foodSug = engine.suggest(Direction.DEBIT, "Swiggy", "Swiggy order");
        UUID resolvedFood = engine.resolveActiveCategoryId(foodSug, List.of(archivedFood, activeOther, activeSalary));
        assertNotEquals(foodId, resolvedFood);
        assertEquals(otherExpenseId, resolvedFood);

        Suggestion salarySug = engine.suggest(Direction.CREDIT, "Employer", "Salary");
        assertEquals(salaryId, engine.resolveActiveCategoryId(salarySug, List.of(archivedFood, activeOther, activeSalary)));
        assertNull(engine.resolveActiveCategoryId(foodSug, List.of(archivedFood)));
    }

    private void assertExpense(String merchant, String description, String expectedCode) {
        Suggestion s = engine.suggest(Direction.DEBIT, merchant, description);
        assertEquals(TransactionClassification.EXPENSE, s.classification());
        assertEquals(expectedCode, s.categoryCode());
    }

    private void assertIncome(String merchant, String description, String expectedCode) {
        Suggestion s = engine.suggest(Direction.CREDIT, merchant, description);
        assertEquals(TransactionClassification.INCOME, s.classification());
        assertEquals(expectedCode, s.categoryCode());
    }
}
