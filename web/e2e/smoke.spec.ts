import { expect, test } from '@playwright/test';

test('app loads without uncaught page errors', async ({ page }) => {
  const pageErrors: Error[] = [];
  page.on('pageerror', (error) => {
    pageErrors.push(error);
  });

  await page.goto('/', { waitUntil: 'domcontentloaded' });

  await expect(
    page.getByRole('heading', { name: 'Your money, one clear picture.' }),
  ).toBeVisible();

  expect(pageErrors).toEqual([]);
});
