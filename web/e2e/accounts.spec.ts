import { expect, test, type Locator, type Page } from '@playwright/test';

function uniqueTag(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.floor(Math.random() * 10000)}`;
}

async function navigateToAccounts(page: Page): Promise<void> {
  const openNavButton = page.getByRole('button', { name: 'Open navigation' });
  if (await openNavButton.isVisible()) {
    await openNavButton.click();
  }

  const sidebar = page.getByRole('complementary', { name: 'Primary' });
  await sidebar.getByRole('button', { name: 'Accounts' }).click();

  await expect(page.getByRole('heading', { level: 1, name: 'Accounts' })).toBeVisible();
}

function accountCard(page: Page, name: string): Locator {
  return page
    .locator('main ul li')
    .filter({ has: page.getByRole('heading', { level: 3, name, exact: true }) })
    .first();
}

async function addAccount(
  page: Page,
  opts: { name: string; type: 'Bank' | 'Savings' | 'Wallet' | 'Cash'; openingBalance: string },
): Promise<void> {
  await page.getByRole('button', { name: 'Add account' }).click();
  const dialog = page.getByRole('dialog', { name: 'Add account' });
  await expect(dialog).toBeVisible();

  await dialog.getByLabel('Account name').fill(opts.name);
  await dialog.getByLabel('Account type').selectOption({ label: opts.type });
  await dialog.getByLabel('Opening balance').fill(opts.openingBalance);
  await dialog.getByRole('button', { name: 'Add account' }).click();
  await expect(dialog).toBeHidden();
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

test.describe('Accounts E2E', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/', { waitUntil: 'domcontentloaded' });
    await navigateToAccounts(page);
  });

  test('loads accounts page and displays existing seeded accounts cleanly on desktop and mobile', async ({
    page,
  }) => {
    const pageErrors: Error[] = [];
    page.on('pageerror', (error) => pageErrors.push(error));

    await expect(page.getByText('Total across 6 accounts')).toBeVisible();
    await expect(page.getByText('₹4,82,350')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Add account' })).toBeVisible();

    const salaryCard = accountCard(page, 'Salary Account');
    await expect(salaryCard).toContainText('Bank');
    await expect(salaryCard).toContainText('₹1,38,500');
    await expect(salaryCard).toContainText('Opening: ₹1,38,500');

    const checkingCard = accountCard(page, 'Everyday Checking');
    await expect(checkingCard).toContainText('Bank');
    await expect(checkingCard).toContainText('₹1,09,300');

    const saverCard = accountCard(page, 'High-Yield Saver');
    await expect(saverCard).toContainText('Savings');
    await expect(saverCard).toContainText('₹1,62,000');

    const cashCard = accountCard(page, 'Cash on Hand');
    await expect(cashCard).toContainText('Cash');
    await expect(cashCard).toContainText('₹8,000');
    await expect(cashCard).toContainText('0 transactions');

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasHorizontalOverflow).toBe(false);
    expect(pageErrors).toEqual([]);
  });

  test('creates, edits, and persists a user account across reload', async ({ page }) => {
    const initialName = uniqueTag('E2E-Vault');
    const updatedName = uniqueTag('E2E-VaultEdited');

    await addAccount(page, { name: initialName, type: 'Savings', openingBalance: '15000' });

    await expect(page.getByText('Total across 7 accounts')).toBeVisible();
    await expect(page.getByText('₹4,97,350')).toBeVisible();

    const createdCard = accountCard(page, initialName);
    await expect(createdCard).toContainText('Savings');
    await expect(createdCard).toContainText('₹15,000');
    await expect(createdCard).toContainText('Opening: ₹15,000');
    await expect(createdCard).toContainText('0 transactions');

    await createdCard.getByRole('button', { name: 'Edit' }).click();
    const editDialog = page.getByRole('dialog', { name: 'Edit account' });
    await expect(editDialog).toBeVisible();

    await editDialog.getByLabel('Account name').fill(updatedName);
    await editDialog.getByLabel('Account type').selectOption({ label: 'Wallet' });
    await editDialog.getByLabel('Opening balance').fill('20500');
    await editDialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(editDialog).toBeHidden();

    await expect(page.getByText('₹5,02,850')).toBeVisible();
    const editedCard = accountCard(page, updatedName);
    await expect(editedCard).toContainText('Wallet');
    await expect(editedCard).toContainText('₹20,500');
    await expect(editedCard).toContainText('Opening: ₹20,500');
    await expect(accountCard(page, initialName)).toHaveCount(0);

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToAccounts(page);

    const persistedCard = accountCard(page, updatedName);
    await expect(persistedCard).toBeVisible();
    await expect(persistedCard).toContainText('Wallet');
    await expect(persistedCard).toContainText('₹20,500');
    await expect(persistedCard).toContainText('Opening: ₹20,500');
    await expect(persistedCard).toContainText('0 transactions');
  });

  test('reflects associated transactions in account balances and transaction counts', async ({
    page,
  }) => {
    const sourceAccount = uniqueTag('E2E-LiveBal');
    const destAccount = uniqueTag('E2E-DestBal');

    await addAccount(page, { name: sourceAccount, type: 'Bank', openingBalance: '10000' });
    await addAccount(page, { name: destAccount, type: 'Savings', openingBalance: '1000' });

    // 1) Expense: -1250 from sourceAccount
    const expDialog = await openAddTransactionModal(page);
    await expDialog.getByRole('tab', { name: 'Expense' }).click();
    await expDialog.getByLabel('Amount').fill('1250');
    await expDialog.getByLabel('Merchant / title').fill(uniqueTag('E2E-AccExp'));
    await expDialog.getByLabel('Category').selectOption({ label: 'Food & Dining' });
    await expDialog.getByLabel('Account', { exact: true }).selectOption({ label: sourceAccount });
    await expDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expDialog).toBeHidden();

    // 2) Income: +3500 to sourceAccount
    const incDialog = await openAddTransactionModal(page);
    await incDialog.getByRole('tab', { name: 'Income' }).click();
    await incDialog.getByLabel('Amount').fill('3500');
    await incDialog.getByLabel('Merchant / title').fill(uniqueTag('E2E-AccInc'));
    await incDialog.getByLabel('Category').selectOption({ label: 'Salary' });
    await incDialog.getByLabel('Account', { exact: true }).selectOption({ label: sourceAccount });
    await incDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(incDialog).toBeHidden();

    // 3) Transfer: 2000 from sourceAccount -> destAccount
    const trfDialog = await openAddTransactionModal(page);
    await trfDialog.getByRole('tab', { name: 'Transfer' }).click();
    await trfDialog.getByLabel('Amount').fill('2000');
    await trfDialog.getByLabel('From account').selectOption({ label: sourceAccount });
    await trfDialog.getByLabel('To account').selectOption({ label: destAccount });
    await trfDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(trfDialog).toBeHidden();

    const sourceCard = accountCard(page, sourceAccount);
    await expect(sourceCard).toContainText('₹10,250');
    await expect(sourceCard).toContainText('Opening: ₹10,000');
    await expect(sourceCard).toContainText('3 transactions');

    const destCard = accountCard(page, destAccount);
    await expect(destCard).toContainText('₹3,000');
    await expect(destCard).toContainText('Opening: ₹1,000');
    await expect(destCard).toContainText('1 transaction');

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToAccounts(page);

    await expect(accountCard(page, sourceAccount)).toContainText('₹10,250');
    await expect(accountCard(page, sourceAccount)).toContainText('3 transactions');
    await expect(accountCard(page, destAccount)).toContainText('₹3,000');
    await expect(accountCard(page, destAccount)).toContainText('1 transaction');
  });

  test('blocks deletion of accounts referenced by transactions', async ({ page }) => {
    // 1) Baseline account referenced by mock transactions
    await page.getByRole('button', { name: 'Delete Salary Account' }).click();
    const baselineDialog = page.getByRole('dialog', { name: 'Cannot delete account' });
    await expect(baselineDialog).toBeVisible();
    await expect(baselineDialog).toContainText('linked transactions');
    await expect(baselineDialog).toContainText('cannot be deleted');
    await expect(baselineDialog.getByRole('button', { name: 'Delete account' })).toHaveCount(0);
    await baselineDialog.getByRole('button', { name: 'Close', exact: true }).click();
    await expect(baselineDialog).toBeHidden();
    await expect(accountCard(page, 'Salary Account')).toBeVisible();

    // 2) User-created account referenced by a user-created transaction
    const protectedName = uniqueTag('E2E-Protected');
    await addAccount(page, { name: protectedName, type: 'Cash', openingBalance: '5000' });

    const expDialog = await openAddTransactionModal(page);
    await expDialog.getByRole('tab', { name: 'Expense' }).click();
    await expDialog.getByLabel('Amount').fill('250');
    await expDialog.getByLabel('Merchant / title').fill(uniqueTag('E2E-ProtTx'));
    await expDialog.getByLabel('Category').selectOption({ label: 'Food & Dining' });
    await expDialog.getByLabel('Account', { exact: true }).selectOption({ label: protectedName });
    await expDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expDialog).toBeHidden();

    await page.getByRole('button', { name: `Delete ${protectedName}` }).click();
    const userDialog = page.getByRole('dialog', { name: 'Cannot delete account' });
    await expect(userDialog).toBeVisible();
    await expect(userDialog).toContainText('1 linked transaction');
    await expect(userDialog.getByRole('button', { name: 'Delete account' })).toHaveCount(0);
    await userDialog.getByRole('button', { name: 'Close', exact: true }).click();
    await expect(userDialog).toBeHidden();
    await expect(accountCard(page, protectedName)).toBeVisible();
  });

  test('deletes an unused user-created account and persists deletion across reload', async ({
    page,
  }) => {
    const unusedName = uniqueTag('E2E-Unused');
    await addAccount(page, { name: unusedName, type: 'Cash', openingBalance: '2500' });

    await expect(page.getByText('Total across 7 accounts')).toBeVisible();
    await expect(accountCard(page, unusedName)).toBeVisible();

    await page.getByRole('button', { name: `Delete ${unusedName}` }).click();
    const deleteDialog = page.getByRole('dialog', { name: 'Delete account' });
    await expect(deleteDialog).toBeVisible();
    await expect(deleteDialog).toContainText('has zero linked transactions');

    await deleteDialog.getByRole('button', { name: 'Delete account' }).click();
    await expect(deleteDialog).toBeHidden();

    await expect(accountCard(page, unusedName)).toHaveCount(0);
    await expect(page.getByText('Total across 6 accounts')).toBeVisible();
    await expect(page.getByText('₹4,82,350')).toBeVisible();

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateToAccounts(page);

    await expect(accountCard(page, unusedName)).toHaveCount(0);
    await expect(page.getByText('Total across 6 accounts')).toBeVisible();
  });
});
