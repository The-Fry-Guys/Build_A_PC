import type { APIRequestContext, Page } from '@playwright/test';
import { addCatalogPart, expect, test } from './fixtures';

const api = 'http://127.0.0.1:8080/api/v1';

async function signIn(page: Page, request: APIRequestContext) {
  const response = await request.post(`${api}/test/token?email=e2e-user@example.test`);
  expect(response.ok()).toBeTruthy();
  const { token } = await response.json();
  await page.addInitScript(value => {
    if (sessionStorage.getItem('e2e.initialized')) return;
    sessionStorage.setItem('buildapc.appJwt', value);
    sessionStorage.setItem('e2e.initialized', '1');
  }, token);
  return { Authorization: `Bearer ${token}` };
}

async function addDemoCpu(page: Page) {
  await page.goto('/parts');
  await addCatalogPart(page, 'Demo CPU');
}

test('expired compatibility session offers sign-in and warns about draft changes', async ({ page, request }) => {
  await signIn(page, request);
  await page.route(`${api}/builds/compatibility/preview`, async route => {
    if (route.request().method() !== 'POST') return route.fallback();
    const response = await route.fetch({ headers: { ...route.request().headers(), authorization: 'Bearer expired-test-token' } });
    expect(response.status()).toBe(401);
    await route.fulfill({ response });
  });

  await addDemoCpu(page);
  const alert = page.getByRole('alert').filter({ hasText: 'Your session ended.' });
  await expect(alert).toContainText('Continuing clears your unsaved build changes.');
  await expect(page.getByText('✓ No detected conflicts', { exact: true })).toHaveCount(0);
  await page.getByRole('button', { name: 'Sign in again', exact: true }).click();
  await expect(page).toHaveURL(new URL('/', page.url()).href);
  await expect(page.getByRole('button', { name: /sign in with github/i })).toBeVisible();
  expect(await page.evaluate(() => sessionStorage.getItem('buildapc.appJwt'))).toBeNull();
});

for (const status of [403, 404]) {
  test(`saved build HTTP ${status} offers a list refresh and keeps the session`, async ({ page, request }) => {
    const headers = await signIn(page, request);
    const name = `E2E saved build ${status} ${Date.now()}`;
    const created = await request.post(`${api}/builds`, { headers, data: { name, parts: [] } });
    expect(created.ok()).toBeTruthy();
    const { id } = await created.json();
    const url = `${api}/builds/${id}`;
    try {
      if (status === 403) {
        const other = await request.post(`${api}/test/token?email=e2e-admin@example.test`);
        expect(other.ok()).toBeTruthy();
        const { token } = await other.json();
        await page.route(url, async route => {
          if (route.request().method() !== 'GET') return route.fallback();
          const response = await route.fetch({ headers: { ...route.request().headers(), authorization: `Bearer ${token}` } });
          expect(response.status()).toBe(403);
          await route.fulfill({ response });
        });
      }

      await page.goto('/builds');
      await page.getByLabel('Search builds', { exact: true }).fill(name);
      const open = page.getByRole('button', { name: `Open in My Build: ${name}` });
      // The previous list can show the row while the debounced search disables it.
      await expect(open).toBeEnabled();
      if (status === 404) {
        expect((await request.delete(url, { headers })).status()).toBe(204);
      }
      await open.click({ timeout: 10_000 });
      const message = status === 403
        ? 'Your account does not have permission to access this saved build.'
        : 'Could not find this saved build.';
      await expect(page.getByRole('alert').filter({ hasText: message })).toBeVisible();
      await expect(page).toHaveURL(/\/builds$/);
      await page.getByRole('button', { name: 'Refresh saved builds', exact: true }).click();
      await expect(open).toHaveCount(status === 403 ? 1 : 0);
      await expect(page.getByRole('alert').filter({ hasText: message })).toHaveCount(0);
      expect(await page.evaluate(() => sessionStorage.getItem('buildapc.appJwt'))).toBeTruthy();
    } finally {
      await request.delete(url, { headers });
    }
  });
}

test('failed save keeps the build name and selected parts for a manual retry', async ({ page, request }) => {
  const headers = await signIn(page, request);
  let failSave = true;
  await page.route(`${api}/builds`, async route => {
    if (!failSave || route.request().method() !== 'POST') return route.fallback();
    await route.fulfill({ status: 500, contentType: 'application/problem+json', json: {
      title: 'Internal Server Error', status: 500,
    } });
  });
  await addDemoCpu(page);
  await page.getByRole('link', { name: 'My Build', exact: true }).click();
  await page.getByRole('button', { name: 'Finalize Build' }).click();
  const name = `E2E retry save ${Date.now()}`;
  await page.getByLabel('Build name').fill(name);
  await page.getByRole('button', { name: 'Submit', exact: true }).click();
  await expect(page.getByRole('alert').filter({ hasText: 'The server could not complete the request for this build.' })).toBeVisible();
  await expect(page.getByLabel('Build name')).toHaveValue(name);

  failSave = false;
  const saved = page.waitForResponse(response => response.url() === `${api}/builds` && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Retry save', exact: true }).click();
  const response = await saved;
  expect(response.ok()).toBeTruthy();
  const build = await response.json();
  try {
    expect(build.name).toBe(name);
    expect(build.parts).toEqual([expect.objectContaining({ name: 'Demo CPU', quantity: 1 })]);
    await expect(page).toHaveURL(/\/builds$/);
  } finally {
    if (build.id) await request.delete(`${api}/builds/${build.id}`, { headers });
  }
});
