-- PaisaSync V2: Seed default development user and 31 built-in categories (18 expense, 13 income)
-- Demo accounts and demo transactions are intentionally NOT seeded here.

INSERT INTO users (id, email, display_name)
VALUES (
    UUID_TO_BIN('00000000-0000-0000-0000-000000000001'),
    'dev@paisasync.local',
    'PaisaSync Dev'
);

-- Built-in Expense Categories (18)
INSERT INTO categories (id, user_id, code, name, name_normalized, type, is_built_in, is_archived, icon_key, accent_class) VALUES
(UUID_TO_BIN('10000000-0000-0000-0000-000000000001'), NULL, 'bills_utilities', 'Bills & Utilities', 'bills & utilities', 'expense', TRUE, FALSE, 'receipt', 'bg-info/10 text-info'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000002'), NULL, 'emi_loan_payments', 'EMI & Loan Payments', 'emi & loan payments', 'expense', TRUE, FALSE, 'landmark', 'bg-chart-coral/10 text-chart-coral'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000003'), NULL, 'entertainment', 'Entertainment', 'entertainment', 'expense', TRUE, FALSE, 'clapperboard', 'bg-chart-lilac/10 text-chart-lilac'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000004'), NULL, 'food_dining', 'Food & Dining', 'food & dining', 'expense', TRUE, FALSE, 'utensils', 'bg-accent/10 text-accent'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000005'), NULL, 'fuel', 'Fuel', 'fuel', 'expense', TRUE, FALSE, 'fuel', 'bg-warn/10 text-warn'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000006'), NULL, 'groceries', 'Groceries', 'groceries', 'expense', TRUE, FALSE, 'shopping_cart', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000007'), NULL, 'health_medical', 'Health & Medical', 'health & medical', 'expense', TRUE, FALSE, 'heart_pulse', 'bg-chart-coral/10 text-chart-coral'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000008'), NULL, 'insurance', 'Insurance', 'insurance', 'expense', TRUE, FALSE, 'shield_check', 'bg-chart-sky/10 text-chart-sky'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000009'), NULL, 'investment', 'Investment', 'investment', 'expense', TRUE, FALSE, 'trending_up', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000010'), NULL, 'personal_care', 'Personal Care', 'personal care', 'expense', TRUE, FALSE, 'sparkles', 'bg-chart-lilac/10 text-chart-lilac'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000011'), NULL, 'rent_housing', 'Rent & Housing', 'rent & housing', 'expense', TRUE, FALSE, 'house', 'bg-muted/15 text-muted'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000012'), NULL, 'shopping', 'Shopping', 'shopping', 'expense', TRUE, FALSE, 'shopping_bag', 'bg-info/10 text-info'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000013'), NULL, 'transport', 'Transport', 'transport', 'expense', TRUE, FALSE, 'car', 'bg-chart-sky/10 text-chart-sky'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000014'), NULL, 'travel', 'Travel', 'travel', 'expense', TRUE, FALSE, 'plane', 'bg-chart-sky/10 text-chart-sky'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000015'), NULL, 'education', 'Education', 'education', 'expense', TRUE, FALSE, 'graduation_cap', 'bg-info/10 text-info'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000016'), NULL, 'family_gifts', 'Family & Gifts', 'family & gifts', 'expense', TRUE, FALSE, 'gift', 'bg-accent/10 text-accent'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000017'), NULL, 'subscriptions', 'Subscriptions', 'subscriptions', 'expense', TRUE, FALSE, 'repeat', 'bg-chart-lilac/10 text-chart-lilac'),
(UUID_TO_BIN('10000000-0000-0000-0000-000000000018'), NULL, 'other', 'Other', 'other', 'expense', TRUE, FALSE, 'banknote', 'bg-muted/15 text-muted');

-- Built-in Income Categories (13)
INSERT INTO categories (id, user_id, code, name, name_normalized, type, is_built_in, is_archived, icon_key, accent_class) VALUES
(UUID_TO_BIN('20000000-0000-0000-0000-000000000001'), NULL, 'salary', 'Salary', 'salary', 'income', TRUE, FALSE, 'briefcase', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000002'), NULL, 'business_income', 'Business Income', 'business income', 'income', TRUE, FALSE, 'building', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000003'), NULL, 'freelance', 'Freelance', 'freelance', 'income', TRUE, FALSE, 'laptop', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000004'), NULL, 'interest', 'Interest', 'interest', 'income', TRUE, FALSE, 'percent', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000005'), NULL, 'bank_deposit', 'Bank Deposit', 'bank deposit', 'income', TRUE, FALSE, 'landmark', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000006'), NULL, 'investment_returns', 'Investment Returns', 'investment returns', 'income', TRUE, FALSE, 'trending_up', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000007'), NULL, 'rental_income', 'Rental Income', 'rental income', 'income', TRUE, FALSE, 'house', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000008'), NULL, 'refund', 'Refund', 'refund', 'income', TRUE, FALSE, 'rotate_ccw', 'bg-accent/10 text-accent'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000009'), NULL, 'reimbursement', 'Reimbursement', 'reimbursement', 'income', TRUE, FALSE, 'receipt_text', 'bg-info/10 text-info'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000010'), NULL, 'rewards_cashback', 'Rewards & Cashback', 'rewards & cashback', 'income', TRUE, FALSE, 'badge_percent', 'bg-accent/10 text-accent'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000011'), NULL, 'gift_received', 'Gift Received', 'gift received', 'income', TRUE, FALSE, 'gift', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000012'), NULL, 'pension', 'Pension', 'pension', 'income', TRUE, FALSE, 'wallet', 'bg-pos/10 text-pos'),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000013'), NULL, 'other_income', 'Other Income', 'other income', 'income', TRUE, FALSE, 'circle_dollar', 'bg-pos/10 text-pos');
