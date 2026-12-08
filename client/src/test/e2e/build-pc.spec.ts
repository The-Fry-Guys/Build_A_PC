import { expect, test } from './fixtures';

const api = 'http://127.0.0.1:8080/api/v1';
const cpuId = '33333333-3333-3333-3333-333333333333';

test('a signed-in user can filter by CPU specs and add the matching part to My Build', async ({ page, request }) => {
  const login = await request.post(`${api}/test/token?email=e2e-user@example.test`);
  expect(login.ok()).toBeTruthy();
  const { token } = await login.json();
  await page.addInitScript(value => sessionStorage.setItem('buildapc.appJwt', value), token);

  for (const q of ['%', '_']) {
    const response = await request.get(`${api}/parts`, { params: { q, category: 'cpu', minCores: 4 } });
    expect(response.ok()).toBeTruthy();
    expect(await response.json()).toMatchObject({ content: [], totalElements: 0 });
  }

  await page.goto('/parts');
  await page.getByRole('button', { name: 'CPU', exact: true }).click();
  const minCores = page.getByLabel('Min cores', { exact: true });
  await minCores.fill('9');
  await expect(page.getByText('No parts match those filters.')).toBeVisible();

  const matchingResponse = page.waitForResponse(response => {
    const url = new URL(response.url());
    return url.pathname === '/api/v1/parts' && url.searchParams.get('q') === cpuId
      && url.searchParams.get('minCores') === '8';
  });
  await page.getByLabel('Search parts', { exact: true }).fill(cpuId);
  await minCores.fill('8');
  const filtered = await matchingResponse;
  expect(filtered.ok()).toBeTruthy();
  expect(await filtered.json()).toMatchObject({ content: [{ part_id: cpuId }], totalElements: 1 });

  await page.getByRole('button', { name: 'View Demo CPU details', exact: true }).click();
  await page.getByRole('button', { name: 'Add to Build', exact: true }).click();
  await page.getByRole('button', { name: 'Close part details', exact: true }).click();
  await page.getByRole('link', { name: 'My Build', exact: true }).click();
  await expect(page).toHaveURL(/\/my-build$/);
  await expect(page.getByText('Demo CPU', { exact: true }).filter({ visible: true })).toBeVisible();
  await expect(page.getByLabel('Build total 199.99 dollars, no budget set')).toBeVisible();
});
