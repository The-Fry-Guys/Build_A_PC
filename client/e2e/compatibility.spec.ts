import AxeBuilder from '@axe-core/playwright';
import { expect, test } from './fixtures';

/** Uses real seeded specifications, HTTP preview requests, and PostgreSQL. */
test('a third M2 drive exceeds two slots and removing it clears the conflict', async ({ page, request }) => {
  const api = 'http://127.0.0.1:8080/api/v1';
  const response = await request.post(`${api}/test/token?email=e2e-user@example.test`);
  expect(response.ok()).toBeTruthy();
  const { token } = await response.json();
  await page.addInitScript(value => sessionStorage.setItem('buildapc.appJwt', value), token);
  await page.goto('/parts');
  const add = async (name: string) => {
    await page.getByLabel('Search parts', { exact: true }).fill(name);
    const card = page.getByText(name, { exact: true }).filter({ visible: true }).locator('..');
    await expect(card).toBeVisible();
    await card.getByRole('button').click();
  };
  await add('Demo Two Slot Board');
  await add('Demo M2 SSD');
  await expect(page.getByText('✓ No detected conflicts', { exact: true }).filter({ visible: true })).toBeVisible();
  const catalogScan = await new AxeBuilder({ page }).analyze();
  expect(catalogScan.violations.filter(v => ['serious', 'critical'].includes(v.impact ?? ''))).toEqual([]);
  await page.getByRole('link', { name: 'My Build', exact: true }).click();
  const increase = page.getByRole('button', { name: 'Increase quantity of Demo M2 SSD', exact: true });
  await increase.click();
  await expect(page.getByText('✓ No detected conflicts', { exact: true }).filter({ visible: true })).toBeVisible();
  await increase.click();
  const conflict = page.getByText('Selected drives need 3 M.2 ports, but Demo Two Slot Board has 2.', { exact: true }).filter({ visible: true });
  await expect(conflict).toBeVisible();
  await expect(page.getByRole('button', { name: 'Finalize Build', exact: true })).toBeEnabled();
  const buildScan = await new AxeBuilder({ page }).analyze();
  expect(buildScan.violations.filter(v => ['serious', 'critical'].includes(v.impact ?? ''))).toEqual([]);
  await page.getByRole('link', { name: 'Parts', exact: true }).click();
  await expect(page.getByText('✕ Compatibility conflicts', { exact: true }).filter({ visible: true })).toBeVisible();
  await page.getByRole('link', { name: 'My Build', exact: true }).click();
  await page.getByRole('button', { name: 'Decrease quantity of Demo M2 SSD', exact: true }).click();
  await expect(conflict).toHaveCount(0);
  await expect(page.getByText('✓ No detected conflicts', { exact: true }).filter({ visible: true })).toBeVisible();
});
