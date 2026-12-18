import { expect, test, type Locator, type Page } from '@playwright/test';

function uniqueTag(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.floor(Math.random() * 10000)}`;
}

async function navigateTo(page: Page, destination: 'Analytics' | 'Transactions'): Promise<void> {
  const openNavButton = page.getByRole('button', { name: 'Open navigation' });
  if (await openNavButton.isVisible()) {
    await openNavButton.click();
  }

  const sidebar = page.getByRole('complementary', { name: 'Primary' });
  await sidebar.getByRole('button', { name: destination }).click();

  await expect(page.getByRole('heading', { level: 1, name: destination })).toBeVisible();
}

async function openAddTransactionModal(page: Page): Promise<Locator> {
  const openNavButton = page.getByRole('button', { name: 'Open navigation' });
  if (await openNavButton.isVisible()) {
    await openNavButton.click();
  }
  const sidebar = page.getByRole('complementary', { name: 'Primary' });
  await sidebar.getByRole('button', { name: 'Add transaction' }).click();
  const dialog = page.getByRole('dialog', { name: 'Add transaction' });
  await expect(dialog).toBeVisible();
  return dialog;
}

function kpiCard(
  page: Page,
  title: 'Total income' | 'Total expenses' | 'Net savings' | 'Savings rate',
): Locator {
  return page
    .locator('main section')
    .filter({ has: page.getByText(title, { exact: true }) })
    .first();
}

function insightCard(
  page: Page,
  title: 'Top category' | 'Largest expense' | 'Avg. daily spend' | 'Month-over-month',
): Locator {
  return page
    .locator('main article')
    .filter({ has: page.getByText(title, { exact: true }) })
    .first();
}

function categoryBreakdownSection(page: Page): Locator {
  return page
    .locator('main section')
    .filter({ has: page.getByRole('heading', { level: 3, name: 'Category breakdown' }) })
    .first();
}

test.describe('Analytics E2E', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/', { waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Analytics');
  });

  test('loads baseline analytics, category breakdown, charts, insights, and responsive layout', async ({
    page,
  }) => {
    const pageErrors: Error[] = [];
    page.on('pageerror', (error) => pageErrors.push(error));

    const timeframeGroup = page.getByRole('group', { name: 'Analytics timeframe' });
    await expect(timeframeGroup.getByRole('button', { name: 'All time' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(page.getByLabel('Custom month')).toBeVisible();

    // Baseline all-time totals (Sep + Oct + Nov 2026 = 48 transactions)
    await expect(kpiCard(page, 'Total income')).toContainText('₹4,12,240');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,30,495');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹2,81,745');
    await expect(kpiCard(page, 'Savings rate')).toContainText('68.3%');
    await expect(kpiCard(page, 'Savings rate')).toContainText('48 transactions');

    // Charts render cleanly
    const incomeVsExpenses = page
      .locator('main section')
      .filter({ has: page.getByRole('heading', { level: 3, name: 'Income vs. expenses' }) })
      .first();
    await expect(incomeVsExpenses.locator('svg.recharts-surface')).toBeVisible();

    const spendingTrend = page
      .locator('main section')
      .filter({ has: page.getByRole('heading', { level: 3, name: 'Spending trend' }) })
      .first();
    await expect(spendingTrend).toContainText('monthly');
    await expect(spendingTrend.locator('svg.recharts-surface')).toBeVisible();

    // Category breakdown
    const breakdown = categoryBreakdownSection(page);
    await expect(breakdown).toContainText('Rent & Housing');
    await expect(breakdown).toContainText('62.5%');
    await expect(breakdown).toContainText('₹81,500');
    await expect(breakdown).toContainText('Food & Dining');

    // Deterministic insights
    await expect(insightCard(page, 'Top category')).toContainText('Rent & Housing');
    await expect(insightCard(page, 'Top category')).toContainText('₹81,500 · 62.5% of spend');
    await expect(insightCard(page, 'Largest expense')).toContainText('Landlord - Flat 4B');
    await expect(insightCard(page, 'Largest expense')).toContainText('₹28,000');
    await expect(insightCard(page, 'Month-over-month')).toContainText('-12.6%');
    await expect(insightCard(page, 'Month-over-month')).toContainText('Oct 2026 → Nov 2026 spend');

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasHorizontalOverflow).toBe(false);
    expect(pageErrors).toEqual([]);
  });

  test('switches preset timeframes and custom month filters accurately', async ({ page }) => {
    const timeframeGroup = page.getByRole('group', { name: 'Analytics timeframe' });
    const spendingTrend = page
      .locator('main section')
      .filter({ has: page.getByRole('heading', { level: 3, name: 'Spending trend' }) })
      .first();

    // Preset: Last 3 months -> daily trend granularity
    await timeframeGroup.getByRole('button', { name: 'Last 3 months' }).click();
    await expect(timeframeGroup.getByRole('button', { name: 'Last 3 months' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(spendingTrend).toContainText('daily');
    await expect(kpiCard(page, 'Total income')).toContainText('₹4,12,240');

    // Preset: Last 6 months & Last 12 months -> monthly trend granularity
    await timeframeGroup.getByRole('button', { name: 'Last 6 months' }).click();
    await expect(timeframeGroup.getByRole('button', { name: 'Last 6 months' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(spendingTrend).toContainText('monthly');

    await timeframeGroup.getByRole('button', { name: 'Last 12 months' }).click();
    await expect(timeframeGroup.getByRole('button', { name: 'Last 12 months' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(spendingTrend).toContainText('monthly');

    // Custom month: November 2026 (21 transactions)
    await page.getByLabel('Custom month').selectOption('2026-11');
    await expect(kpiCard(page, 'Total income')).toContainText('₹1,45,240');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹42,176');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹1,03,064');
    await expect(kpiCard(page, 'Savings rate')).toContainText('71.0%');
    await expect(kpiCard(page, 'Savings rate')).toContainText('21 transactions');
    await expect(spendingTrend).toContainText('daily');

    await expect(categoryBreakdownSection(page)).toContainText('Rent & Housing');
    await expect(categoryBreakdownSection(page)).toContainText('66.4%');
    await expect(insightCard(page, 'Top category')).toContainText('Rent & Housing');
    await expect(insightCard(page, 'Month-over-month')).toContainText('Select 2+ months to compare');
  });

  test('updates analytics live without reload and excludes transfers and loans', async ({
    page,
  }) => {
    // 1) Add Expense (+1500)
    const expDialog = await openAddTransactionModal(page);
    await expDialog.getByRole('tab', { name: 'Expense' }).click();
    await expDialog.getByLabel('Amount').fill('1500');
    await expDialog.getByLabel('Merchant / title').fill(uniqueTag('E2E-AnlExp'));
    await expDialog.getByLabel('Category').selectOption({ label: 'Food & Dining' });
    await expDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await expDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expDialog).toBeHidden();

    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,31,995');
    await expect(kpiCard(page, 'Total income')).toContainText('₹4,12,240');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹2,80,245');
    await expect(kpiCard(page, 'Savings rate')).toContainText('49 transactions');

    // 2) Add Income (+10000)
    const incDialog = await openAddTransactionModal(page);
    await incDialog.getByRole('tab', { name: 'Income' }).click();
    await incDialog.getByLabel('Amount').fill('10000');
    await incDialog.getByLabel('Merchant / title').fill(uniqueTag('E2E-AnlInc'));
    await incDialog.getByLabel('Category').selectOption({ label: 'Salary' });
    await incDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Salary Account' });
    await incDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(incDialog).toBeHidden();

    await expect(kpiCard(page, 'Total income')).toContainText('₹4,22,240');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,31,995');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹2,90,245');
    await expect(kpiCard(page, 'Savings rate')).toContainText('50 transactions');

    // 3) Add Transfer (20000) -> must NOT affect income, expenses, savings, or count
    const trfDialog = await openAddTransactionModal(page);
    await trfDialog.getByRole('tab', { name: 'Transfer' }).click();
    await trfDialog.getByLabel('Amount').fill('20000');
    await trfDialog.getByLabel('From account').selectOption({ label: 'Salary Account' });
    await trfDialog.getByLabel('To account').selectOption({ label: 'High-Yield Saver' });
    await trfDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(trfDialog).toBeHidden();

    await expect(kpiCard(page, 'Total income')).toContainText('₹4,22,240');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,31,995');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹2,90,245');
    await expect(kpiCard(page, 'Savings rate')).toContainText('50 transactions');

    // 4) Add Loan Received (30000) -> must NOT affect income, expenses, savings, or count
    const loanDialog = await openAddTransactionModal(page);
    await loanDialog.getByRole('tab', { name: 'Loan' }).click();
    await loanDialog.getByLabel('Amount').fill('30000');
    await loanDialog.getByLabel('Lender / Source').fill(uniqueTag('E2E-AnlLoan'));
    await loanDialog.getByLabel('Receiving account').selectOption({ label: 'Everyday Checking' });
    await loanDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(loanDialog).toBeHidden();

    await expect(kpiCard(page, 'Total income')).toContainText('₹4,22,240');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,31,995');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹2,90,245');
    await expect(kpiCard(page, 'Savings rate')).toContainText('50 transactions');
  });

  test('recalculates analytics when a user-created transaction is edited or deleted', async ({
    page,
  }) => {
    const merchant = uniqueTag('E2E-AnlEdit');

    const expDialog = await openAddTransactionModal(page);
    await expDialog.getByRole('tab', { name: 'Expense' }).click();
    await expDialog.getByLabel('Amount').fill('2000');
    await expDialog.getByLabel('Merchant / title').fill(merchant);
    await expDialog.getByLabel('Category').selectOption({ label: 'Travel' });
    await expDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await expDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expDialog).toBeHidden();

    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,32,495');
    await expect(categoryBreakdownSection(page)).toContainText('Travel');
    await expect(categoryBreakdownSection(page)).toContainText('₹2,000');

    // Edit transaction in Transactions page
    await navigateTo(page, 'Transactions');
    await page.locator('main ul li button').filter({ hasText: merchant }).first().click();
    await page.getByRole('dialog').getByRole('button', { name: 'Edit' }).click();
    const editDialog = page.getByRole('dialog', { name: 'Edit transaction' });
    await editDialog.getByLabel('Amount').fill('5000');
    await editDialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(editDialog).toBeHidden();

    await navigateTo(page, 'Analytics');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,35,495');
    await expect(categoryBreakdownSection(page)).toContainText('₹5,000');

    // Delete transaction in Transactions page
    await navigateTo(page, 'Transactions');
    await page.locator('main ul li button').filter({ hasText: merchant }).first().click();
    await page.getByRole('dialog').getByRole('button', { name: 'Delete' }).click();

    await navigateTo(page, 'Analytics');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹1,30,495');
    await expect(categoryBreakdownSection(page)).not.toContainText('Travel');
  });

  test('renders zero-data period empty states safely when period has no income or expenses', async ({
    page,
  }) => {
    // Create a transfer-only month (2025-01) so the month exists in Custom month
    // while having zero income and zero expense transactions
    const trfDialog = await openAddTransactionModal(page);
    await trfDialog.getByRole('tab', { name: 'Transfer' }).click();
    await trfDialog.getByLabel('Amount').fill('1000');
    await trfDialog.getByLabel('From account').selectOption({ label: 'Salary Account' });
    await trfDialog.getByLabel('To account').selectOption({ label: 'High-Yield Saver' });
    await trfDialog.getByLabel('Date').fill('2025-01-15');
    await trfDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(trfDialog).toBeHidden();

    await page.getByLabel('Custom month').selectOption('2025-01');

    await expect(kpiCard(page, 'Total income')).toContainText('₹0');
    await expect(kpiCard(page, 'Total expenses')).toContainText('₹0');
    await expect(kpiCard(page, 'Net savings')).toContainText('₹0');
    await expect(kpiCard(page, 'Savings rate')).toContainText('—');
    await expect(kpiCard(page, 'Savings rate')).toContainText('0 transactions');

    await expect(page.getByText('No expense trend data in this period')).toBeVisible();
    await expect(page.getByText('No expense transactions in this period')).toBeVisible();

    await expect(insightCard(page, 'Top category')).toContainText('No expenses in period');
    await expect(insightCard(page, 'Largest expense')).toContainText('No expenses in period');
    await expect(insightCard(page, 'Avg. daily spend')).toContainText('Across 0 active days');
    await expect(insightCard(page, 'Month-over-month')).toContainText('Select 2+ months to compare');
  });
});
