import { expect, test, type Page } from '@playwright/test';

async function navigateTo(page: Page, destination: 'Budgets' | 'Settings'): Promise<void> {
  const openNavButton = page.getByRole('button', { name: 'Open navigation' });
  if (await openNavButton.isVisible()) {
    await openNavButton.click();
  }

  const sidebar = page.getByRole('complementary', { name: 'Primary' });
  await sidebar.getByRole('button', { name: destination }).click();

  await expect(page.getByRole('heading', { level: 1, name: destination })).toBeVisible();
}

test.describe('Settings long category name overflow regression', () => {
  test('keeps long unbroken custom category names within viewport with clickable actions', async ({
    page,
  }) => {
    const longCategoryName = `E2EUnbrokenCategoryName_${String(Date.now()).slice(-10)}`;

    await page.goto('/', { waitUntil: 'domcontentloaded' });
    await navigateTo(page, 'Settings');

    // Create a long unbroken custom expense category (36 chars <= 40 char limit)
    await page.getByRole('button', { name: 'Add category' }).click();
    const catDialog = page.getByRole('dialog', { name: 'Add custom category' });
    await expect(catDialog).toBeVisible();
    await catDialog.getByRole('tab', { name: 'Expense' }).click();
    await catDialog.getByLabel('Category name').fill(longCategoryName);
    await catDialog.getByRole('button', { name: 'Add category' }).click();
    await expect(catDialog).toBeHidden();

    // Link a budget so the category transitions to in-use (exposing Archive)
    await navigateTo(page, 'Budgets');
    await page.getByRole('button', { name: 'Add budget' }).click();
    const budgetDialog = page.getByRole('dialog', { name: 'Add budget' });
    await expect(budgetDialog).toBeVisible();
    await budgetDialog.getByLabel('Expense category').selectOption({ label: longCategoryName });
    await budgetDialog.getByLabel('Monthly limit').fill('2500');
    await budgetDialog.getByRole('button', { name: 'Add budget' }).click();
    await expect(budgetDialog).toBeHidden();

    // Return to Settings and verify no horizontal overflow and non-overlapping, clickable actions
    await navigateTo(page, 'Settings');

    const hasOverflowActive = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasOverflowActive).toBe(false);

    const renameBtn = page.getByRole('button', { name: `Rename ${longCategoryName}` });
    const archiveBtn = page.getByRole('button', { name: `Archive ${longCategoryName}` });
    await expect(renameBtn).toBeVisible();
    await expect(archiveBtn).toBeVisible();

    const viewportWidth = page.viewportSize()?.width ?? 0;
    const renameBox = await renameBtn.boundingBox();
    const archiveBox = await archiveBtn.boundingBox();
    expect(renameBox).not.toBeNull();
    expect(archiveBox).not.toBeNull();
    if (renameBox && archiveBox) {
      expect(renameBox.x + renameBox.width).toBeLessThanOrEqual(archiveBox.x + 1);
      expect(archiveBox.x + archiveBox.width).toBeLessThanOrEqual(viewportWidth);
    }

    // Archive button must be directly clickable without pointer interception
    await archiveBtn.click();
    const archiveDialog = page.getByRole('dialog', { name: 'Archive category' });
    await expect(archiveDialog).toBeVisible();
    await archiveDialog.getByRole('button', { name: 'Archive category' }).click();
    await expect(archiveDialog).toBeHidden();

    // Verify archived row also stays within viewport and Restore button is clickable
    const hasOverflowArchived = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );
    expect(hasOverflowArchived).toBe(false);

    const restoreBtn = page.getByRole('button', { name: `Restore ${longCategoryName}` });
    await expect(restoreBtn).toBeVisible();
    const restoreBox = await restoreBtn.boundingBox();
    expect(restoreBox).not.toBeNull();
    if (restoreBox) {
      expect(restoreBox.x + restoreBox.width).toBeLessThanOrEqual(viewportWidth);
    }
    await restoreBtn.click();
    await expect(page.getByRole('button', { name: `Archive ${longCategoryName}` })).toBeVisible();
  });
});
