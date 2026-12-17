import { expect, test, type Locator, type Page } from '@playwright/test';

function uniqueTag(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.floor(Math.random() * 10000)}`;
}

async function navigateTo(page: Page, destination: 'Budgets' | 'Settings'): Promise<void> {
  const openNavButton = page.getByRole('button', { name: 'Open navigation' });
  if (await openNavButton.isVisible()) {
    await openNavButton.click();
  }

  const sidebar = page.getByRole('complementary', { name: 'Primary' });
  await sidebar.getByRole('button', { name: destination }).click();

  await expect(page.getByRole('heading', { level: 1, name: destination })).toBeVisible();
}

function budgetCard(page: Page, categoryName: string): Locator {
  return page
    .locator('main ul li')
    .filter({ has: page.getByRole('heading', { level: 3, name: categoryName, exact: true }) })
    .first();
}

async function addBudget(
  page: Page,
  opts: { categoryLabel: string; limit: string; month?: string },
): Promise<void> {
  await page.getByRole('button', { name: 'Add budget' }).click();
  const dialog = page.getByRole('dialog', { name: 'Add budget' });
  await expect(dialog).toBeVisible();

  if (opts.month) {
    await dialog.getByLabel('Month', { exact: true }).fill(opts.month);
  }
  await dialog.getByLabel('Expense category').selectOption({ label: opts.categoryLabel });
  await dialog.getByLabel('Monthly limit').fill(opts.limit);
  await dialog.getByRole('button', { name: 'Add budget' }).click();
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

test.describe('Budgets E2E', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/', { waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Budgets');
  });

  test('loads budgets page cleanly on desktop and mobile viewports', async ({ page }) => {
    const pageErrors: Error[] = [];
    page.on('pageerror', (error) => pageErrors.push(error));

    const monthGroup = page.getByRole('group', { name: 'Budget month' });
    await expect(monthGroup).toBeVisible();
    await expect(monthGroup.getByRole('button', { name: 'Previous month' })).toBeVisible();
    await expect(monthGroup.getByRole('button', { name: 'Next month' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Add budget' })).toBeVisible();
    await expect(page.getByRole('heading', { level: 2, name: /No budgets for/ })).toBeVisible();

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasHorizontalOverflow).toBe(false);
    expect(pageErrors).toEqual([]);
  });

  test('creates, edits, enforces duplicate restriction, and persists budgets across reload', async ({
    page,
  }) => {
    await addBudget(page, { categoryLabel: 'Food & Dining', limit: '5000' });

    const card = budgetCard(page, 'Food & Dining');
    await expect(card).toBeVisible();
    await expect(card).toContainText('0 expenses');
    await expect(card).toContainText('On track');
    await expect(card).toContainText('₹0');
    await expect(card).toContainText('of ₹5,000');
    await expect(card).toContainText('₹5,000 left');
    await expect(card).toContainText('0.0%');

    await expect(page.getByText('Total budgeted')).toBeVisible();
    await expect(page.getByText('0.0% of monthly budget used')).toBeVisible();

    // Duplicate category/month restriction
    await page.getByRole('button', { name: 'Add budget' }).click();
    const dupDialog = page.getByRole('dialog', { name: 'Add budget' });
    await expect(dupDialog).toBeVisible();
    await dupDialog.getByLabel('Expense category').selectOption({ label: 'Food & Dining' });
    await dupDialog.getByLabel('Monthly limit').fill('3000');
    await dupDialog.getByRole('button', { name: 'Add budget' }).click();
    await expect(dupDialog.getByRole('alert')).toHaveText(
      'A budget for this category and month already exists',
    );
    await dupDialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(dupDialog).toBeHidden();

    // Edit budget limit
    await card.getByRole('button', { name: 'Edit' }).click();
    const editDialog = page.getByRole('dialog', { name: 'Edit budget' });
    await expect(editDialog).toBeVisible();
    await editDialog.getByLabel('Monthly limit').fill('8000');
    await editDialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(editDialog).toBeHidden();

    await expect(card).toContainText('of ₹8,000');
    await expect(card).toContainText('₹8,000 left');

    // Verify persistence across reload
    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Budgets');

    const persistedCard = budgetCard(page, 'Food & Dining');
    await expect(persistedCard).toBeVisible();
    await expect(persistedCard).toContainText('of ₹8,000');
  });

  test('updates spending progress for matching expenses and ignores income, transfers, and loans', async ({
    page,
  }) => {
    await addBudget(page, { categoryLabel: 'Food & Dining', limit: '5000' });
    await addBudget(page, { categoryLabel: 'Transport', limit: '2000' });

    // 1) Matching Food & Dining expense: 4200 (84% -> Near limit)
    const expFood = await openAddTransactionModal(page);
    await expFood.getByRole('tab', { name: 'Expense' }).click();
    await expFood.getByLabel('Amount').fill('4200');
    await expFood.getByLabel('Merchant / title').fill(uniqueTag('E2E-FoodExp'));
    await expFood.getByLabel('Category').selectOption({ label: 'Food & Dining' });
    await expFood.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await expFood.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expFood).toBeHidden();

    // 2) Matching Transport expense: 2500 (125% -> Overspent)
    const expTransport = await openAddTransactionModal(page);
    await expTransport.getByRole('tab', { name: 'Expense' }).click();
    await expTransport.getByLabel('Amount').fill('2500');
    await expTransport.getByLabel('Merchant / title').fill(uniqueTag('E2E-TransExp'));
    await expTransport.getByLabel('Category').selectOption({ label: 'Transport' });
    await expTransport.getByLabel('Account', { exact: true }).selectOption({ label: 'Everyday Checking' });
    await expTransport.getByRole('button', { name: 'Add transaction' }).click();
    await expect(expTransport).toBeHidden();

    // 3) Income transaction (must not reduce or inflate budget spending)
    const incDialog = await openAddTransactionModal(page);
    await incDialog.getByRole('tab', { name: 'Income' }).click();
    await incDialog.getByLabel('Amount').fill('50000');
    await incDialog.getByLabel('Merchant / title').fill(uniqueTag('E2E-BudgetInc'));
    await incDialog.getByLabel('Category').selectOption({ label: 'Salary' });
    await incDialog.getByLabel('Account', { exact: true }).selectOption({ label: 'Salary Account' });
    await incDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(incDialog).toBeHidden();

    // 4) Transfer transaction (must not affect budget spending)
    const trfDialog = await openAddTransactionModal(page);
    await trfDialog.getByRole('tab', { name: 'Transfer' }).click();
    await trfDialog.getByLabel('Amount').fill('3000');
    await trfDialog.getByLabel('From account').selectOption({ label: 'Salary Account' });
    await trfDialog.getByLabel('To account').selectOption({ label: 'High-Yield Saver' });
    await trfDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(trfDialog).toBeHidden();

    // 5) Loan received transaction (must not affect budget spending)
    const loanDialog = await openAddTransactionModal(page);
    await loanDialog.getByRole('tab', { name: 'Loan' }).click();
    await loanDialog.getByLabel('Amount').fill('10000');
    await loanDialog.getByLabel('Lender / Source').fill(uniqueTag('E2E-BudgetLoan'));
    await loanDialog.getByLabel('Receiving account').selectOption({ label: 'Everyday Checking' });
    await loanDialog.getByRole('button', { name: 'Add transaction' }).click();
    await expect(loanDialog).toBeHidden();

    const foodCard = budgetCard(page, 'Food & Dining');
    await expect(foodCard).toContainText('₹4,200');
    await expect(foodCard).toContainText('of ₹5,000');
    await expect(foodCard).toContainText('1 expense');
    await expect(foodCard).toContainText('Near limit');
    await expect(foodCard).toContainText('₹800 left');
    await expect(foodCard).toContainText('84.0%');

    const transportCard = budgetCard(page, 'Transport');
    await expect(transportCard).toContainText('₹2,500');
    await expect(transportCard).toContainText('of ₹2,000');
    await expect(transportCard).toContainText('1 expense');
    await expect(transportCard).toContainText('Overspent');
    await expect(transportCard).toContainText('Over by ₹500');
    await expect(transportCard).toContainText('125.0%');

    await expect(page.getByText('1 near limit')).toBeVisible();
    await expect(page.getByText('1 overspent')).toBeVisible();
  });

  test('calculates category spending across baseline transactions for November 2026', async ({
    page,
  }) => {
    await addBudget(page, { categoryLabel: 'Food & Dining', limit: '5000', month: '2026-11' });

    await expect(page.getByText('November 2026')).toBeVisible();
    const foodCard = budgetCard(page, 'Food & Dining');
    // Nov 2026 baseline food_dining: Swiggy 342 + BigBasket 1855 + Zepto 486 + CCD 310 + Zomato 486 = 3479
    await expect(foodCard).toContainText('₹3,479');
    await expect(foodCard).toContainText('5 expenses');
    await expect(foodCard).toContainText('On track');
    await expect(foodCard).toContainText('₹1,521 left');
  });

  test('deletes a user-created budget and persists deletion across reload', async ({ page }) => {
    await addBudget(page, { categoryLabel: 'Shopping', limit: '4000' });
    await expect(budgetCard(page, 'Shopping')).toBeVisible();

    await page.getByRole('button', { name: 'Delete Shopping budget' }).click();
    const deleteDialog = page.getByRole('dialog', { name: 'Delete budget' });
    await expect(deleteDialog).toBeVisible();
    await deleteDialog.getByRole('button', { name: 'Delete budget', exact: true }).click();
    await expect(deleteDialog).toBeHidden();

    await expect(budgetCard(page, 'Shopping')).toHaveCount(0);
    await expect(page.getByRole('heading', { level: 2, name: /No budgets for/ })).toBeVisible();

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Budgets');
    await expect(budgetCard(page, 'Shopping')).toHaveCount(0);
    await expect(page.getByRole('heading', { level: 2, name: /No budgets for/ })).toBeVisible();
  });

  test('preserves archived custom category safely when editing an existing budget', async ({
    page,
  }) => {
    const customCategoryName = `E2E-Arch-${Math.floor(Math.random() * 100000)}`;

    // 1) Create a custom expense category in Settings
    await navigateTo(page, 'Settings');
    await page.getByRole('button', { name: 'Add category' }).click();
    const catDialog = page.getByRole('dialog', { name: 'Add custom category' });
    await expect(catDialog).toBeVisible();
    await catDialog.getByRole('tab', { name: 'Expense' }).click();
    await catDialog.getByLabel('Category name').fill(customCategoryName);
    await catDialog.getByRole('button', { name: 'Add category' }).click();
    await expect(catDialog).toBeHidden();

    // 2) Create a budget for the custom category
    await navigateTo(page, 'Budgets');
    await addBudget(page, { categoryLabel: customCategoryName, limit: '3000' });
    await expect(budgetCard(page, customCategoryName)).toContainText('of ₹3,000');

    // 3) Archive the in-use custom category in Settings
    await navigateTo(page, 'Settings');
    await page.getByRole('button', { name: `Archive ${customCategoryName}` }).click();
    const archiveDialog = page.getByRole('dialog', { name: 'Archive category' });
    await expect(archiveDialog).toBeVisible();
    await archiveDialog.getByRole('button', { name: 'Archive category' }).click();
    await expect(archiveDialog).toBeHidden();

    // 4) Return to Budgets: new-budget selector excludes archived category,
    //    while editing the existing budget preserves it safely
    await navigateTo(page, 'Budgets');
    await expect(budgetCard(page, customCategoryName)).toContainText('of ₹3,000');

    await page.getByRole('button', { name: 'Add budget' }).click();
    const addDialog = page.getByRole('dialog', { name: 'Add budget' });
    await expect(
      addDialog.getByLabel('Expense category').locator('option', { hasText: customCategoryName }),
    ).toHaveCount(0);
    await addDialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(addDialog).toBeHidden();

    await budgetCard(page, customCategoryName).getByRole('button', { name: 'Edit' }).click();
    const editDialog = page.getByRole('dialog', { name: 'Edit budget' });
    await expect(editDialog).toBeVisible();
    await expect(
      editDialog.getByLabel('Expense category').locator('option:checked'),
    ).toHaveText(`${customCategoryName} (Archived)`);
    await editDialog.getByLabel('Monthly limit').fill('4500');
    await editDialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(editDialog).toBeHidden();

    await expect(budgetCard(page, customCategoryName)).toContainText('of ₹4,500');

    await page.reload({ waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Budgets');
    await expect(budgetCard(page, customCategoryName)).toContainText('of ₹4,500');
  });
});
