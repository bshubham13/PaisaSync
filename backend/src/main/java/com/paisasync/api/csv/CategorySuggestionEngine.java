package com.paisasync.api.csv;

import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.csv.ParsedCsvStatement.Direction;
import com.paisasync.api.transaction.TransactionClassification;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Deterministic classification and built-in category suggestion engine using V2 category codes.
 * Defaults Debit -> EXPENSE and Credit -> INCOME; never auto-classifies TRANSFER or LOAN_RECEIVED.
 */
@Component
public class CategorySuggestionEngine {

    public static final String CODE_FOOD_DINING = "food_dining";
    public static final String CODE_GROCERIES = "groceries";
    public static final String CODE_TRANSPORT = "transport";
    public static final String CODE_FUEL = "fuel";
    public static final String CODE_SHOPPING = "shopping";
    public static final String CODE_BILLS_UTILITIES = "bills_utilities";
    public static final String CODE_SUBSCRIPTIONS = "subscriptions";
    public static final String CODE_HEALTH_MEDICAL = "health_medical";
    public static final String CODE_OTHER_EXPENSE = "other";

    public static final String CODE_SALARY = "salary";
    public static final String CODE_INTEREST = "interest";
    public static final String CODE_REFUND = "refund";
    public static final String CODE_REWARDS_CASHBACK = "rewards_cashback";
    public static final String CODE_REIMBURSEMENT = "reimbursement";
    public static final String CODE_OTHER_INCOME = "other_income";

    private record KeywordRule(Pattern pattern, String categoryCode) {
    }

    private static final List<KeywordRule> EXPENSE_RULES = List.of(
            rule("netflix|spotify|amazon prime|prime video|hotstar|youtube premium|apple music|subscriptions?",
                    CODE_SUBSCRIPTIONS),
            rule("swiggy|zomato|restaurants?|cafes?|bistro|dominos|starbucks|mcdonald|kfc|food court",
                    CODE_FOOD_DINING),
            rule("blinkit|zepto|bigbasket|big basket|instamart|dmart|grocer(?:y|ies)|supermarket",
                    CODE_GROCERIES),
            rule("uber|ola|rapido|metro|irctc|railway",
                    CODE_TRANSPORT),
            rule("iocl|bpcl|hpcl|petrol|diesel|fuel|indian oil|bharat petroleum",
                    CODE_FUEL),
            rule("amazon|flipkart|myntra|ajio|nykaa|meesho",
                    CODE_SHOPPING),
            rule("airtel|jio|vodafone|bsnl|electricity|broadband|bescom|tata power|water bill|gas bill|recharge",
                    CODE_BILLS_UTILITIES),
            rule("apollo|pharmeasy|1mg|netmeds|hospital|clinic|pharmacy|medical",
                    CODE_HEALTH_MEDICAL)
    );

    private static final List<KeywordRule> INCOME_RULES = List.of(
            rule("salary|payroll|stipend|wages",
                    CODE_SALARY),
            rule("interest|int pd|sb int",
                    CODE_INTEREST),
            rule("refund|reversal|chargeback",
                    CODE_REFUND),
            rule("cashback|cash back|rewards?",
                    CODE_REWARDS_CASHBACK),
            rule("reimbursement|reimburse",
                    CODE_REIMBURSEMENT)
    );

    public record Suggestion(TransactionClassification classification, String categoryCode) {
    }

    public Suggestion suggest(Direction direction, String merchant, String description) {
        if (direction == null) {
            throw new IllegalArgumentException("Direction is required");
        }
        String text = ((merchant != null ? merchant : "") + " " + (description != null ? description : ""))
                .toLowerCase(Locale.ENGLISH);

        if (direction == Direction.DEBIT) {
            for (KeywordRule rule : EXPENSE_RULES) {
                if (rule.pattern().matcher(text).find()) {
                    return new Suggestion(TransactionClassification.EXPENSE, rule.categoryCode());
                }
            }
            return new Suggestion(TransactionClassification.EXPENSE, CODE_OTHER_EXPENSE);
        }

        for (KeywordRule rule : INCOME_RULES) {
            if (rule.pattern().matcher(text).find()) {
                return new Suggestion(TransactionClassification.INCOME, rule.categoryCode());
            }
        }
        return new Suggestion(TransactionClassification.INCOME, CODE_OTHER_INCOME);
    }

    /** Resolves a suggested category code against active (non-archived) categories of matching type. */
    public UUID resolveActiveCategoryId(Suggestion suggestion, List<CategoryEntity> categories) {
        if (suggestion == null || categories == null || categories.isEmpty()) {
            return null;
        }
        CategoryType expectedType = suggestion.classification() == TransactionClassification.INCOME
                ? CategoryType.income
                : CategoryType.expense;
        String fallbackCode = expectedType == CategoryType.income ? CODE_OTHER_INCOME : CODE_OTHER_EXPENSE;

        UUID fallbackId = null;
        for (CategoryEntity cat : categories) {
            if (cat.isArchived() || cat.getType() != expectedType) {
                continue;
            }
            if (suggestion.categoryCode().equals(cat.getCode())) {
                return cat.getId();
            }
            if (fallbackCode.equals(cat.getCode())) {
                fallbackId = cat.getId();
            }
        }
        return fallbackId;
    }

    private static KeywordRule rule(String regexBody, String categoryCode) {
        return new KeywordRule(Pattern.compile("\\b(?:" + regexBody + ")\\b", Pattern.CASE_INSENSITIVE), categoryCode);
    }
}
