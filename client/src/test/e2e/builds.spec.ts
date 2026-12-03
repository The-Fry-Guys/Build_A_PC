import { expect, test } from '@playwright/test';

const api = 'http://127.0.0.1:8080/api/v1';

test('a signed-in user can save and reopen a build with a budget', async ({ page, request }) => {
  test.setTimeout(180_000);
  const login = await request.post(`${api}/test/token?email=e2e-user@example.test`);
  expect(login.ok()).toBeTruthy();
  const { token } = await login.json();
  const buildName = `E2E Budget Build ${Date.now()}`;
  await page.addInitScript((value) => sessionStorage.setItem('buildapc.appJwt', value), token);

  await page.goto('/parts');
  await expect(page.getByText('Demo CPU', { exact: true })).toBeVisible({ timeout: 60_000 });
  const cpu = page.getByText('Demo CPU', { exact: true }).locator('..');
  await cpu.getByRole('button', { name: 'Add to Build' }).click();
  await page.getByRole('link', { name: 'My Build', exact: true }).click();
  await expect(page.getByText('Demo CPU', { exact: true }).filter({ visible: true })).toBeVisible();
  await page.getByRole('button', { name: 'Set Budget' }).click();
  await page.getByLabel('Maximum budget').fill('500');
  await page.getByRole('button', { name: 'Submit budget' }).click();
  await expect(page.getByText('$199.99/$500.00')).toBeVisible();
  await page.getByRole('button', { name: 'Finalize Build' }).click();
  await page.getByLabel('Build name').fill(buildName);
  await page.getByRole('button', { name: 'Submit', exact: true }).click();
  await expect(page).toHaveURL(/\/builds$/);
  const savedBuild = page.getByText(buildName, { exact: true }).filter({ visible: true }).locator('..');
  await expect(savedBuild).toBeVisible();
  await expect(savedBuild.getByText('Budget: $500.00')).toBeVisible();
  await savedBuild.getByRole('button', { name: 'Edit Build' }).click();
  await expect(page).toHaveURL(/\/alex-pc$/);
  await expect(page.getByText('Demo CPU', { exact: true }).filter({ visible: true })).toBeVisible();
  await expect(page.getByText('$199.99/$500.00').filter({ visible: true })).toBeVisible();
});
