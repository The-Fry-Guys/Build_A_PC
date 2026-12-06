import { expect, test } from './fixtures';

/** Pairs a simulated API database-error response with the real API's recovery response. */
test('a failed catalog request shows Retry and recovers without fabricated parts', async ({ page }) => {
  let unavailable = true;
  await page.route('**/api/v1/parts**', async route => {
    if (!unavailable) return route.fallback();
    await route.fulfill({ status: 500, contentType: 'application/problem+json', json: {
      type: 'about:blank', title: 'Internal Server Error', status: 500,
      detail: 'An unexpected error occurred.', instance: '/api/v1/parts',
    } });
  });
  await page.goto('/parts');
  const error = page.getByText('Could not load parts catalog. Check your connection and try again.', { exact: true });
  await expect(error).toBeVisible();
  await expect(page.getByText('Demo CPU', { exact: true })).toHaveCount(0);
  unavailable = false;
  await page.getByText('Retry', { exact: true }).click();
  await expect(page.getByText('Demo CPU', { exact: true })).toBeVisible();
  await expect(error).toHaveCount(0);
});
