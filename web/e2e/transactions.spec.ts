import { expect, test, type Locator, type Page } from '@playwright/test';

function uniqueTag(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.floor(Math.random() * 10000)}`;
}

async function navigateToTransactions(page: Page): Promise<void> {
  const openNavButton = page.getByRole('button', { name: 'Open navigation' });
  if (await openNavButton.isVisible()) {
    await openNavButton.click();
  }

  const sidebar = page.getByRole('complementary', { name: 'Primary' });
  await sidebar.getByRole('button', { name: 'Transactions' }).click();

  await expect(page.getByRole('heading', { level: 1, name: 'Transactions' })).toBeVisible();
}

async function openAddTransactionModal(page: Page): Promise<Locator> {
  await page.getByRole('banner').getByRole('button', { name: /^Add( transaction)?$/ }).click();
  const dialog = page.getByRole('dialog', { name: 'Add transaction' });
  await expect(dialog).toBeVisible();
  return dialog;
}

function summaryCard(page: Page, label: 'Transactions' | 'Income' | 'Expenses'): Locator {
  return page
    .locator('article')
    .filter({ has: page.getByText(label, { exact: true }) })
    .first();
}

function filterTab(page: Page, label: 'All' | 'Income' | 'Expense' | 'Transfers'): Locator {
  return page.getByRole('tablist', { name: 'Transaction type' }).getByRole('tab', { name: label });
}

function transactionRow(page: Page, text: string | RegExp): Locator {
  return page.locator('main ul li button').filter({ hasText: text }).first();
}

test.describe('Transactions E2E', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/', { waitUntil: 'domcontentloaded' });
    await navigateToTransactions(page);
  });

  test('loads transactions page cleanly on desktop and mobile viewports', async ({ page }) => {
    const pageErrors: Error[] = [];
    page.on('pageerror', (error) => pageErrors.push(error));

    await expect(page.getByPlaceholder('Search by merchant or description')).toBeVisible();
    await expect(filterTab(page, 'All')).toHaveAttribute('aria-selected', 'true');
    await expect(filterTab(page, 'Income')).toBeVisible();
    await expect(filterTab(page, 'Expense')).toBeVisible();
    await expect(filterTab(page, 'Transfers')).toBeVisible();

    await expect(summaryCard(page, 'Transactions')).toBeVisible();
    await expect(summaryCard(page, 'Income')).toBeVisible();
    await expect(summaryCard(page, 'Expenses')).toBeVisible();

    await expect(transactionRow(page, 'Amazon')).toBeVisible();
    await expect(transactionRow(page, 'Meridian Tech')).toBeVisible();

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasHorizontalOverflow).toBe(false);
    expect(pageErrors).toEqual([]);
  });

  test('searches transactions and resets from empty state', async ({ page }) => {
    const searchInput = page.getByPlaceholder('Search by merchant or description');

    await searchInput.fill('Meridian Tech');
    await expect(transactionRow(page, 'Meridian Tech')).toBeVisible();
    await expect(page.locator('main ul li button', { hasText: 'Swiggy' })).toHaveCount(0);

    await searchInput.fill('__no_matching_transaction_e2e__');
    await expect(page.getByRole('heading', { name: 'No matching transactions' })).toBeVisible();

    await page.getByRole('button', { name: 'Clear search & filters' }).click();
    await expect(searchInput).toHaveValue('');
    await expect(transactionRow(page, 'Swiggy')).toBeVisible();
  });

  test('filters by Income, Expense, and Transfers', async ({ page }) => {
    await filterTab(page, 'Income').click();
    await expect(filterTab(page, 'Income')).toHaveAttribute('aria-selected', 'true');
    await expect(transactionRow(page, 'Meridian Tech')).toBeVisible();
    await expect(page.locator('main ul li button', { hasText: 'Swiggy' })).toHaveCount(0);

    await filterTab(page, 'Expense').click();
    await expect(filterTab(page, 'Expense')).toHaveAttribute('aria-selected', 'true');
    await expect(transactionRow(page, 'Swiggy')).toBeVisible();
    await expect(page.locator('main ul li button', { hasText: 'Meridian Tech' })).toHaveCount(0);

    await filterTab(page, 'Transfers').click();
    await expect(filterTab(page, 'Transfers')).toHaveAttribute('aria-selected', 'true');
    await expect(page.getByRole('heading', { name: 'No matching transactions' })).toBeVisible();
    await expect(summaryCard(page, 'Transactions')).toContainText('0');
  });

  test('adds Expense and Income transactions and persists them across reload', async ({ page }) => {
    const expenseMerchant = uniqueTag('E2E-Expense');
    const incomeMerchant = uniqueTag('E2E-Income');

    // Add Expense
    const expenseDialog = await openAddTransactionModal(page);
    await expenseDialog.getByRole('tab', { name: 'Expense' }).click();
    await expenseDialog.getByLabel('Amount').fill('450');
    await expenseDialog.getByLabel('Merchant / title').fill(expenseMerchant);
    await expenseDialog.getByLabel('Category').selectOption({ label: 'Food & Dining' });
    await expenseDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await expenseDialog.getByLabel(/Description/).fill('E2E expense note');
    await expenseDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expenseDialog).toBeHidden();

    // Add Income
    const incomeDialog = await openAddTransactionModal(page);
    await incomeDialog.getByRole('tab', { name: 'Income' }).click();
    await incomeDialog.getByLabel('Amount').fill('12000');
    await incomeDialog.getByLabel('Merchant / title').fill(incomeMerchant);
    await incomeDialog.getByLabel('Category').selectOption({ label: 'Salary' });
    await incomeDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Salary Account' });
    await incomeDialog.getByLabel(/Description/).fill('E2E income note');
    await incomeDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(incomeDialog).toBeHidden();

    await expect(transactionRow(page, expenseMerchant)).toContainText('−₹450');
    await expect(transactionRow(page, incomeMerchant)).toContainText('+₹12,000');

    await filterTab(page, 'Expense').click();
    await expect(transactionRow(page, expenseMerchant)).toBeVisible();
    await expect(page.locator('main ul li button', { hasText: incomeMerchant })).toHaveCount(0);

    await filterTab(page, 'Income').click();
    await expect(transactionRow(page, incomeMerchant)).toBeVisible();
    await expect(page.locator('main ul li button', { hasText: expenseMerchant })).toHaveCount(0);

    // Reload and verify persistence
    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToTransactions(page);

    await expect(transactionRow(page, expenseMerchant)).toBeVisible();
    await expect(transactionRow(page, incomeMerchant)).toBeVisible();
  });

  test('adds Transfer and Loan Received without counting them as income or expenses', async ({
    page,
  }) => {
    const baselineIncomeText = await summaryCard(page, 'Income').innerText();
    const baselineExpensesText = await summaryCard(page, 'Expenses').innerText();

    const transferNote = uniqueTag('E2E-TransferNote');
    const loanLender = uniqueTag('E2E-Lender');

    // Add Transfer between two different accounts
    const transferDialog = await openAddTransactionModal(page);
    await transferDialog.getByRole('tab', { name: 'Transfer' }).click();
    await transferDialog.getByLabel('Amount').fill('5000');
    await transferDialog.getByLabel('From account').selectOption({ label: 'Salary Account' });
    await transferDialog.getByLabel('To account').selectOption({ label: 'High-Yield Saver' });
    await transferDialog.getByLabel(/Description/).fill(transferNote);
    await transferDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(transferDialog).toBeHidden();

    const transferTitle = 'Transfer: Salary Account → High-Yield Saver';
    await expect(transactionRow(page, transferTitle)).toBeVisible();

    // Summary Income & Expenses must remain unchanged after Transfer
    expect(await summaryCard(page, 'Income').innerText()).toBe(baselineIncomeText);
    expect(await summaryCard(page, 'Expenses').innerText()).toBe(baselineExpensesText);

    // Add Loan Received
    const loanDialog = await openAddTransactionModal(page);
    await loanDialog.getByRole('tab', { name: 'Loan' }).click();
    await loanDialog.getByLabel('Amount').fill('25000');
    await loanDialog.getByLabel('Lender / Source').fill(loanLender);
    await loanDialog.getByLabel('Receiving account').selectOption({ label: 'Everyday Checking' });
    await loanDialog.getByLabel(/Description/).fill('Bridge loan');
    await loanDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(loanDialog).toBeHidden();

    await expect(transactionRow(page, loanLender)).toContainText('Loan received');

    // Summary Income & Expenses must STILL remain unchanged after Loan Received
    expect(await summaryCard(page, 'Income').innerText()).toBe(baselineIncomeText);
    expect(await summaryCard(page, 'Expenses').innerText()).toBe(baselineExpensesText);

    // Transfers tab shows only the transfer, and reports ₹0 income & ₹0 expenses
    await filterTab(page, 'Transfers').click();
    await expect(transactionRow(page, transferTitle)).toBeVisible();
    await expect(page.locator('main ul li button', { hasText: loanLender })).toHaveCount(0);
    await expect(summaryCard(page, 'Income')).toContainText('₹0');
    await expect(summaryCard(page, 'Expenses')).toContainText('₹0');

    // Loan Received must NOT appear in Income or Expense tabs
    await filterTab(page, 'Income').click();
    await expect(page.locator('main ul li button', { hasText: loanLender })).toHaveCount(0);
    await expect(page.locator('main ul li button', { hasText: transferTitle })).toHaveCount(0);

    await filterTab(page, 'Expense').click();
    await expect(page.locator('main ul li button', { hasText: loanLender })).toHaveCount(0);
    await expect(page.locator('main ul li button', { hasText: transferTitle })).toHaveCount(0);

    // Persist after reload
    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToTransactions(page);
    await expect(transactionRow(page, transferTitle)).toBeVisible();
    await expect(transactionRow(page, loanLender)).toBeVisible();
  });

  test('edits and deletes a user-created transaction and persists changes across reload', async ({
    page,
  }) => {
    const initialMerchant = uniqueTag('E2E-EditSource');
    const updatedMerchant = uniqueTag('E2E-EditUpdated');

    // Create user transaction
    const createDialog = await openAddTransactionModal(page);
    await createDialog.getByRole('tab', { name: 'Expense' }).click();
    await createDialog.getByLabel('Amount').fill('300');
    await createDialog.getByLabel('Merchant / title').fill(initialMerchant);
    await createDialog.getByLabel('Category').selectOption({ label: 'Food & Dining' });
    await createDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await createDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(createDialog).toBeHidden();

    // Open details and Edit
    await transactionRow(page, initialMerchant).click();
    const detailsDialog = page.getByRole('dialog');
    await expect(detailsDialog.getByRole('heading', { name: initialMerchant })).toBeVisible();
    await detailsDialog.getByRole('button', { name: 'Edit' }).click();

    const editDialog = page.getByRole('dialog', { name: 'Edit transaction' });
    await expect(editDialog).toBeVisible();
    await editDialog.getByLabel('Amount').fill('650');
    await editDialog.getByLabel('Merchant / title').fill(updatedMerchant);
    await editDialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(editDialog).toBeHidden();

    await expect(transactionRow(page, updatedMerchant)).toContainText('−₹650');
    await expect(page.locator('main ul li button', { hasText: initialMerchant })).toHaveCount(0);

    // Verify edit persists after reload
    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToTransactions(page);
    await expect(transactionRow(page, updatedMerchant)).toContainText('−₹650');

    // Delete user-created transaction
    await transactionRow(page, updatedMerchant).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Delete' }).click();
    await expect(page.locator('main ul li button', { hasText: updatedMerchant })).toHaveCount(0);

    // Verify deletion persists after reload
    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToTransactions(page);
    await expect(page.locator('main ul li button', { hasText: updatedMerchant })).toHaveCount(0);
  });
});
