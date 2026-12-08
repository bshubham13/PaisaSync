import type { MockTransaction } from '../dashboard/mockData'

/**
 * PaisaSync — full Transactions page mock dataset.
 *
 * CLEARLY FICTIONAL demo records for presentation only. Richer than the 5
 * dashboard "recent" rows so the page can exercise search, filters and date
 * grouping. Account ids reference `ACCOUNTS` in the dashboard mock data.
 * Ordered newest-first for the list. Uses stable category IDs (Phase 8.5 Stage 3).
 */
export const TRANSACTIONS: MockTransaction[] = [
  // ---- November 2026 (current month) ----
  { id: 't-048', merchant: 'Amazon', category: 'shopping', date: '2026-11-30', type: 'debit', amount: 1249, accountId: 'a-2', description: 'Order #403-2219 - Kitchen supplies' },
  { id: 't-047', merchant: 'Swiggy', category: 'food_dining', date: '2026-11-30', type: 'debit', amount: 342, accountId: 'a-2', description: 'Dinner delivery - Biryani House' },
  { id: 't-046', merchant: 'Uber', category: 'transport', date: '2026-11-29', type: 'debit', amount: 268, accountId: 'a-2', description: 'Airport ride - Trip to Bengaluru' },
  { id: 't-045', merchant: 'Landlord - Flat 4B', category: 'rent_housing', date: '2026-11-29', type: 'debit', amount: 28000, accountId: 'a-2', description: 'November rent, flat 4B' },
  { id: 't-044', merchant: 'Myntra', category: 'shopping', date: '2026-11-28', type: 'debit', amount: 1920, accountId: 'a-5', description: 'Winter jacket - order #284' },
  { id: 't-043', merchant: 'Netflix', category: 'entertainment', date: '2026-11-28', type: 'debit', amount: 649, accountId: 'a-2', description: 'Monthly subscription' },
  { id: 't-042', merchant: 'Paytm Recharge', category: 'entertainment', date: '2026-11-27', type: 'debit', amount: 399, accountId: 'a-5', description: 'Mobile prepaid top-up' },
  { id: 't-041', merchant: 'BigBasket', category: 'food_dining', date: '2026-11-27', type: 'debit', amount: 1855, accountId: 'a-2', description: 'Weekly groceries' },
  { id: 't-040', merchant: 'Apollo Pharmacy', category: 'health_medical', date: '2026-11-26', type: 'debit', amount: 748, accountId: 'a-3', description: 'Prescription refill' },
  { id: 't-039', merchant: 'Meridian Tech', category: 'other_income', date: '2026-11-26', type: 'credit', amount: 138500, accountId: 'a-1', description: 'November salary credit' },
  { id: 't-038', merchant: 'IRCTC', category: 'transport', date: '2026-11-25', type: 'debit', amount: 1240, accountId: 'a-2', description: 'Train ticket - Mumbai express' },
  { id: 't-037', merchant: 'Amazon Refund', category: 'refund', date: '2026-11-24', type: 'credit', amount: 1100, accountId: 'a-2', description: 'Return of damaged speakers' },
  { id: 't-036', merchant: 'PVR Cinemas', category: 'entertainment', date: '2026-11-23', type: 'debit', amount: 540, accountId: 'a-5', description: 'Movie night - 2 tickets' },
  { id: 't-035', merchant: 'Zepto', category: 'food_dining', date: '2026-11-22', type: 'debit', amount: 486, accountId: 'a-5', description: 'Quick grocery' },
  { id: 't-034', merchant: 'HP Petrol', category: 'transport', date: '2026-11-21', type: 'debit', amount: 2900, accountId: 'a-4', description: 'Fuel top-up' },
  { id: 't-033', merchant: 'Interest - HYS', category: 'other_income', date: '2026-11-20', type: 'credit', amount: 2140, accountId: 'a-3', description: 'Monthly interest on savings' },

  // ---- October 2026 ----
  { id: 't-032', merchant: 'Meridian Tech', category: 'other_income', date: '2026-10-26', type: 'credit', amount: 126400, accountId: 'a-1', description: 'October salary credit' },
  { id: 't-031', merchant: 'Domino’s', category: 'food_dining', date: '2026-10-25', type: 'debit', amount: 745, accountId: 'a-5', description: 'Weekend pizza' },
  { id: 't-030', merchant: 'Croma', category: 'shopping', date: '2026-10-24', type: 'debit', amount: 12990, accountId: 'a-2', description: 'Wireless earbuds' },
  { id: 't-029', merchant: 'Rent - Flat 4B', category: 'rent_housing', date: '2026-10-22', type: 'debit', amount: 27500, accountId: 'a-2', description: 'October rent' },
  { id: 't-028', merchant: 'Fortis Clinic', category: 'health_medical', date: '2026-10-20', type: 'debit', amount: 1680, accountId: 'a-3', description: 'Consultation + tests' },
  { id: 't-027', merchant: 'BigBasket', category: 'food_dining', date: '2026-10-19', type: 'debit', amount: 1680, accountId: 'a-2', description: 'Weekly groceries' },
  { id: 't-026', merchant: 'Uber', category: 'transport', date: '2026-10-18', type: 'debit', amount: 412, accountId: 'a-2', description: 'Downtown commute' },
  { id: 't-025', merchant: 'Freelance - DApp', category: 'other_income', date: '2026-10-15', type: 'credit', amount: 12000, accountId: 'a-1', description: 'Web consulting payout' },
  { id: 't-024', merchant: 'BookMyShow', category: 'entertainment', date: '2026-10-12', type: 'debit', amount: 380, accountId: 'a-5', description: 'Concert ticket' },
  { id: 't-023', merchant: 'Apollo Pharmacy', category: 'health_medical', date: '2026-10-08', type: 'debit', amount: 620, accountId: 'a-3', description: 'Vitamins restock' },
  { id: 't-022', merchant: 'Flipkart', category: 'shopping', date: '2026-10-05', type: 'debit', amount: 2250, accountId: 'a-2', description: 'Office desk lamp' },

  // ---- September 2026 ----
  { id: 't-021', merchant: 'Meridian Tech', category: 'other_income', date: '2026-09-26', type: 'credit', amount: 118000, accountId: 'a-1', description: 'September salary credit' },
  { id: 't-020', merchant: 'Rent - Flat 4B', category: 'rent_housing', date: '2026-09-24', type: 'debit', amount: 26000, accountId: 'a-2', description: 'September rent' },
  { id: 't-019', merchant: 'Swiggy', category: 'food_dining', date: '2026-09-22', type: 'debit', amount: 284, accountId: 'a-5', description: 'Lunch delivery' },
  { id: 't-018', merchant: 'Indian Oil', category: 'transport', date: '2026-09-20', type: 'debit', amount: 2600, accountId: 'a-4', description: 'Fuel top-up' },
  { id: 't-017', merchant: 'BigBasket', category: 'food_dining', date: '2026-09-19', type: 'debit', amount: 1540, accountId: 'a-2', description: 'Weekly groceries' },
  { id: 't-016', merchant: 'Amazon', category: 'shopping', date: '2026-09-18', type: 'debit', amount: 899, accountId: 'a-2', description: 'Mouse + mat' },
  { id: 't-015', merchant: 'Nike', category: 'shopping', date: '2026-09-16', type: 'debit', amount: 4599, accountId: 'a-5', description: 'Running shoes' },
  { id: 't-014', merchant: 'Doctor Appointment', category: 'health_medical', date: '2026-09-14', type: 'debit', amount: 900, accountId: 'a-3', description: 'Specialist consult' },
  { id: 't-013', merchant: 'IRCTC', category: 'transport', date: '2026-09-12', type: 'debit', amount: 980, accountId: 'a-2', description: 'Sleeper ticket' },
  { id: 't-012', merchant: 'Freelance - Nova', category: 'other_income', date: '2026-09-10', type: 'credit', amount: 8500, accountId: 'a-1', description: 'UI design project' },
  { id: 't-011', merchant: 'Zepto', category: 'food_dining', date: '2026-09-08', type: 'debit', amount: 376, accountId: 'a-5', description: 'Late-night munchies' },
  { id: 't-010', merchant: 'Hotstar', category: 'entertainment', date: '2026-09-06', type: 'debit', amount: 899, accountId: 'a-2', description: 'Sports pack' },
  { id: 't-009', merchant: 'PhonePe Cashback', category: 'rewards_cashback', date: '2026-09-05', type: 'credit', amount: 120, accountId: 'a-5', description: 'Cashback reward' },
  { id: 't-008', merchant: 'Metro Card', category: 'transport', date: '2026-09-04', type: 'debit', amount: 520, accountId: 'a-2', description: 'Metro recharge' },
  { id: 't-007', merchant: 'Starbucks', category: 'food_dining', date: '2026-09-03', type: 'debit', amount: 465, accountId: 'a-5', description: 'Coffee + pastry' },
  { id: 't-006', merchant: 'Interest - HYS', category: 'other_income', date: '2026-09-02', type: 'credit', amount: 1980, accountId: 'a-3', description: 'Monthly interest on savings' },

  // ---- A few extra to round out November and exercise grouping ----
  { id: 't-005', merchant: 'Amazon', category: 'shopping', date: '2026-11-30', type: 'debit', amount: 600, accountId: 'a-5', description: 'Socks pack' },
  { id: 't-004', merchant: 'Quickr', category: 'other_income', date: '2026-11-28', type: 'credit', amount: 3500, accountId: 'a-5', description: 'Sold old phone accessories' },
  { id: 't-003', merchant: 'Cafe Coffee Day', category: 'food_dining', date: '2026-11-28', type: 'debit', amount: 310, accountId: 'a-5', description: 'Work meetup' },
  { id: 't-002', merchant: 'Uber', category: 'transport', date: '2026-11-28', type: 'debit', amount: 184, accountId: 'a-2', description: 'Short city trip' },
  { id: 't-001', merchant: 'Zomato', category: 'food_dining', date: '2026-11-26', type: 'debit', amount: 486, accountId: 'a-2', description: 'Dinner - Pasta night' },
]
