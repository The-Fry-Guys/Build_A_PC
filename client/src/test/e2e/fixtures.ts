import { expect, test as base, type Page } from '@playwright/test';

/** Prevents fixture credentials from being sent to an API outside the local test stack. */
export const test = base.extend<{ apiIsolation: void }>({
  apiIsolation: [async ({ context }, use) => {
    const blocked: string[] = [];
    await context.route('**/api/v1/**', async (route) => {
      const url = new URL(route.request().url());
      if (url.origin !== 'http://127.0.0.1:8080') {
        blocked.push(`${url.origin}${url.pathname}`);
        await route.abort('blockedbyclient');
        return;
      }
      await route.fallback();
    });
    await use();
    expect(blocked, 'Blocked API calls outside the local test stack. Check the Expo test environment.').toEqual([]);
  }, { auto: true }],
});

/** Opens the details dialog for the catalog result with the given part name. */
export async function openPartDetails(page: Page, name: string) {
  await page.getByRole('button').filter({ has: page.getByText(name, { exact: true }) }).click({ timeout: 15_000 });
  const details = page.getByRole('dialog', { name: `${name} details`, exact: true });
  await expect(details).toBeVisible();
  return details;
}

/** Adds a part through the catalog dialog and returns to the catalog. */
export async function addCatalogPart(page: Page, name: string) {
  const details = await openPartDetails(page, name);
  await details.getByRole('button', { name: 'Add to Build', exact: true }).click({ timeout: 10_000 });
  await expect(details.getByRole('button', { name: 'Added to Build', exact: true })).toBeVisible();
  await details.getByRole('button', { name: 'Close part details', exact: true }).click();
  await expect(details).toBeHidden();
}

export { expect } from '@playwright/test';
