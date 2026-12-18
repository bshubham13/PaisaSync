import { expect, test, type Locator, type Page } from '@playwright/test';

function shortTag(prefix: string): string {
  return `${prefix}-${Math.floor(10000 + Math.random() * 90000)}`;
}

async function navigateTo(
  page: Page,
  destination: 'Settings' | 'Transactions' | 'Budgets',
): Promise<void> {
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

async function createCustomCategory(
  page: Page,
  opts: { name: string; type: 'Expense' | 'Income' },
): Promise<void> {
  await page.getByRole('button', { name: 'Add category' }).click();
  const dialog = page.getByRole('dialog', { name: 'Add custom category' });
  await expect(dialog).toBeVisible();
  await dialog.getByRole('tab', { name: opts.type }).click();
  await dialog.getByLabel('Category name').fill(opts.name);
  await dialog.getByRole('button', { name: 'Add category' }).click();
  await expect(dialog).toBeHidden();
}

function categoryRow(page: Page, name: string): Locator {
  return page.locator('main ul li').filter({ has: page.getByText(name, { exact: true }) }).first();
}

test.describe('Settings E2E', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/', { waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Settings');
  });

  test('loads settings, displays built-in categories without destructive controls, and checks layout', async ({
    page,
  }) => {
    const pageErrors: Error[] = [];
    page.on('pageerror', (error) => pageErrors.push(error));

    await expect(page.getByRole('heading', { level: 2, name: 'Category Management' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Add category' })).toBeVisible();

    const typeTabs = page.getByRole('tablist', { name: 'Category type filter' });
    await expect(typeTabs.getByRole('tab', { name: 'Expense' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    await expect(page.getByRole('heading', { level: 3, name: 'Active (18)' })).toBeVisible();

    const foodRow = categoryRow(page, 'Food & Dining');
    await expect(foodRow).toContainText('Built-in');
    await expect(page.getByRole('button', { name: 'Rename Food & Dining' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Archive Food & Dining' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Delete Food & Dining' })).toHaveCount(0);

    // Switch to Income tab (13 built-in income categories)
    await typeTabs.getByRole('tab', { name: 'Income' }).click();
    await expect(typeTabs.getByRole('tab', { name: 'Income' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    await expect(page.getByRole('heading', { level: 3, name: 'Active (13)' })).toBeVisible();

    const salaryRow = categoryRow(page, 'Salary');
    await expect(salaryRow).toContainText('Built-in');
    await expect(page.getByRole('button', { name: 'Rename Salary' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Delete Salary' })).toHaveCount(0);

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasHorizontalOverflow).toBe(false);
    expect(pageErrors).toEqual([]);
  });

  test('validates empty, overly long, and duplicate category names', async ({ page }) => {
    const customName = shortTag('E2E-ValCat');
    await createCustomCategory(page, { name: customName, type: 'Expense' });

    await page.getByRole('button', { name: 'Add category' }).click();
    const dialog = page.getByRole('dialog', { name: 'Add custom category' });
    await expect(dialog).toBeVisible();

    // Empty name
    await dialog.getByLabel('Category name').fill('   ');
    await dialog.getByRole('button', { name: 'Add category' }).click();
    await expect(dialog.getByRole('alert')).toHaveText('Enter a category name');

    // Over 40 characters
    await dialog.getByLabel('Category name').fill('A'.repeat(41));
    await dialog.getByRole('button', { name: 'Add category' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      'Category name must be 40 characters or fewer',
    );

    // Case-insensitive duplicate of built-in category
    await dialog.getByLabel('Category name').fill('food & dining');
    await dialog.getByRole('button', { name: 'Add category' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      'A expense category with this name already exists',
    );

    // Case-insensitive duplicate of custom category
    await dialog.getByLabel('Category name').fill(customName.toLowerCase());
    await dialog.getByRole('button', { name: 'Add category' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      'A expense category with this name already exists',
    );

    await dialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(dialog).toBeHidden();
  });

  test('creates, renames, deletes custom categories and persists across reload', async ({
    page,
  }) => {
    const expName = shortTag('E2E-ExpCat');
    const expRenamed = shortTag('E2E-ExpRen');
    const incName = shortTag('E2E-IncCat');

    // Create custom expense and income categories
    await createCustomCategory(page, { name: expName, type: 'Expense' });
    await expect(page.getByRole('heading', { level: 3, name: 'Active (19)' })).toBeVisible();
    await expect(categoryRow(page, expName)).toContainText('Custom');

    await createCustomCategory(page, { name: incName, type: 'Income' });
    await expect(page.getByRole('heading', { level: 3, name: 'Active (14)' })).toBeVisible();
    await expect(categoryRow(page, incName)).toContainText('Custom');

    // Rename custom expense category
    await page.getByRole('tablist', { name: 'Category type filter' }).getByRole('tab', { name: 'Expense' }).click();
    await page.getByRole('button', { name: `Rename ${expName}` }).click();
    const renameDialog = page.getByRole('dialog', { name: 'Rename category' });
    await expect(renameDialog).toBeVisible();
    await renameDialog.getByLabel('Category name').fill(expRenamed);
    await renameDialog.getByRole('button', { name: 'Save name' }).click();
    await expect(renameDialog).toBeHidden();

    await expect(categoryRow(page, expRenamed)).toBeVisible();
    await expect(categoryRow(page, expName)).toHaveCount(0);

    // Reload and verify renamed expense & custom income persist
    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Settings');
    await expect(categoryRow(page, expRenamed)).toBeVisible();

    await page.getByRole('tablist', { name: 'Category type filter' }).getByRole('tab', { name: 'Income' }).click();
    await expect(categoryRow(page, incName)).toBeVisible();

    // Delete unused custom income category and verify persistence after reload
    await page.getByRole('button', { name: `Delete ${incName}` }).click();
    const deleteDialog = page.getByRole('dialog', { name: 'Delete category' });
    await expect(deleteDialog).toBeVisible();
    await deleteDialog.getByRole('button', { name: 'Delete category', exact: true }).click();
    await expect(deleteDialog).toBeHidden();

    await expect(categoryRow(page, incName)).toHaveCount(0);
    await expect(page.getByRole('heading', { level: 3, name: 'Active (13)' })).toBeVisible();

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Settings');
    await page.getByRole('tablist', { name: 'Category type filter' }).getByRole('tab', { name: 'Income' }).click();
    await expect(categoryRow(page, incName)).toHaveCount(0);
  });

  test('archives and restores in-use categories while preserving existing transactions and budgets', async ({
    page,
  }) => {
    const customCat = shortTag('E2E-LifeCat');
    const txMerchant = shortTag('E2E-LifeTx');

    // 1) Create custom expense category
    await createCustomCategory(page, { name: customCat, type: 'Expense' });

    // 2) Link both a Transaction and a Budget to the custom category
    const txDialog = await openAddTransactionModal(page);
    await txDialog.getByRole('tab', { name: 'Expense' }).click();
    await txDialog.getByLabel('Amount').fill('750');
    await txDialog.getByLabel('Merchant / title').fill(txMerchant);
    await txDialog.getByLabel('Category').selectOption({ label: customCat });
    await txDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await txDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(txDialog).toBeHidden();

    await navigateTo(page, 'Budgets');
    await page.getByRole('button', { name: 'Add budget' }).click();
    const budgetDialog = page.getByRole('dialog', { name: 'Add budget' });
    await budgetDialog.getByLabel('Expense category').selectOption({ label: customCat });
    await budgetDialog.getByLabel('Monthly limit').fill('2000');
    await budgetDialog.getByRole('button', { name: 'Add budget' }).click();
    await expect(budgetDialog).toBeHidden();

    // 3) In Settings, in-use category exposes Archive (not Delete) -> archive it
    await navigateTo(page, 'Settings');
    await expect(categoryRow(page, customCat)).toContainText('Custom · In use');
    await expect(page.getByRole('button', { name: `Delete ${customCat}` })).toHaveCount(0);

    await page.getByRole('button', { name: `Archive ${customCat}` }).click();
    const archiveDialog = page.getByRole('dialog', { name: 'Archive category' });
    await expect(archiveDialog).toBeVisible();
    await archiveDialog.getByRole('button', { name: 'Archive category' }).click();
    await expect(archiveDialog).toBeHidden();

    await expect(page.getByRole('heading', { level: 3, name: 'Archived (1)' })).toBeVisible();
    await expect(categoryRow(page, customCat)).toContainText('Archived · Custom');

    // Toggle Show archived categories off and back on
    const showArchived = page.getByLabel('Show archived categories');
    await showArchived.uncheck();
    await expect(categoryRow(page, customCat)).toHaveCount(0);
    await showArchived.check();
    await expect(categoryRow(page, customCat)).toBeVisible();

    // 4) Archived category is excluded from new transaction selectors
    const newTxDialog = await openAddTransactionModal(page);
    await newTxDialog.getByRole('tab', { name: 'Expense' }).click();
    await expect(
      newTxDialog.getByLabel('Category').locator('option', { hasText: customCat }),
    ).toHaveCount(0);
    await newTxDialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(newTxDialog).toBeHidden();

    // 5) Existing transaction and budget referencing archived category remain valid
    await navigateTo(page, 'Transactions');
    const txBtn = page.locator('main ul li button').filter({ hasText: txMerchant }).first();
    await expect(txBtn).toContainText(customCat);
    await txBtn.click();
    const txDetails = page.getByRole('dialog');
    await expect(txDetails).toContainText(`${customCat} (Archived)`);
    await txDetails.getByRole('button', { name: 'Close transaction details' }).click();

    await navigateTo(page, 'Budgets');
    const budgetCard = page
      .locator('main ul li')
      .filter({ has: page.getByRole('heading', { level: 3, name: customCat, exact: true }) })
      .first();
    await expect(budgetCard).toContainText('₹750');
    await expect(budgetCard).toContainText('of ₹2,000');

    // 6) Restore category in Settings, verify persistence after reload, and verify selectable again
    await navigateTo(page, 'Settings');
    await page.getByRole('button', { name: `Restore ${customCat}` }).click();
    await expect(page.getByRole('heading', { level: 3, name: 'Archived (1)' })).toHaveCount(0);
    await expect(categoryRow(page, customCat)).toContainText('Custom · In use');

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Settings');
    await expect(categoryRow(page, customCat)).toBeVisible();

    const restoredTxDialog = await openAddTransactionModal(page);
    await restoredTxDialog.getByRole('tab', { name: 'Expense' }).click();
    await expect(
      restoredTxDialog.getByLabel('Category').locator('option', { hasText: customCat }),
    ).toHaveCount(1);
    await restoredTxDialog.getByRole('button', { name: 'Cancel' }).click();
  });
});
