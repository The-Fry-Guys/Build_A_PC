import { expect, test } from './fixtures';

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
  const savedBuild = page.getByRole('listitem').filter({ has: page.getByText(buildName, { exact: true }) }).filter({ visible: true });
  await expect(savedBuild).toBeVisible();
  await expect(savedBuild.getByLabel('Budget: $500.00', { exact: true })).toBeVisible();
  await savedBuild.getByRole('button', { name: `Open in My Build: ${buildName}` }).click();
  await expect(page).toHaveURL(/\/my-build$/);
  await expect(page.getByText('Demo CPU', { exact: true }).filter({ visible: true })).toBeVisible();
  await expect(page.getByText('$199.99/$500.00').filter({ visible: true })).toBeVisible();

  // Editing only a saved budget must not replace its name or selected parts.
  await page.getByRole('button', { name: 'Edit Budget', exact: true }).click();
  await page.getByLabel('Maximum budget').fill('600');
  await page.getByRole('button', { name: 'Submit budget' }).click();
  await page.getByRole('button', { name: 'Save Build', exact: true }).click();
  const patched = page.waitForResponse(response => response.request().method() === 'PATCH'
    && response.url().startsWith(`${api}/builds/`), { timeout: 15_000 });
  await page.getByRole('button', { name: 'Submit', exact: true }).click();
  const patchResponse = await patched;
  expect(patchResponse.ok()).toBeTruthy();
  expect(patchResponse.request().postDataJSON()).toEqual({ budget: 600 });
  const updated = await patchResponse.json();
  expect(updated.name).toBe(buildName);
  expect(updated.parts).toEqual([expect.objectContaining({ name: 'Demo CPU', quantity: 1 })]);
  await expect(page).toHaveURL(/\/builds$/);
  await expect(savedBuild.getByLabel('Budget: $600.00', { exact: true })).toBeVisible();
  await page.reload();
  await expect(savedBuild.getByLabel('Budget: $600.00', { exact: true })).toBeVisible();
  await savedBuild.getByRole('button', { name: `Open in My Build: ${buildName}` }).click();
  await expect(page.getByText('$199.99/$600.00').filter({ visible: true })).toBeVisible();
});

test('profile display-name edits use PATCH and survive reloading', async ({ page, request }) => {
  const login = await request.post(`${api}/test/token?email=e2e-user@example.test`);
  expect(login.ok()).toBeTruthy();
  const { token, user } = await login.json();
  const displayName = `E2E Member ${Date.now()}`;
  await page.addInitScript(value => sessionStorage.setItem('buildapc.appJwt', value), token);
  try {
    await page.goto('/profile');
    await page.getByPlaceholder('Enter display name').fill(displayName);
    const patched = page.waitForResponse(response => response.request().method() === 'PATCH' && response.url() === `${api}/me`, { timeout: 15_000 });
    await page.getByText('Save Changes', { exact: true }).click();
    const response = await patched;
    expect(response.ok()).toBeTruthy();
    expect(response.request().postDataJSON()).toEqual({ displayName });
    const profile = await response.json();
    expect(profile.email).toBe('e2e-user@example.test');
    expect(profile.role).toBe('USER');
    await page.reload();
    await expect(page.getByPlaceholder('Enter display name')).toHaveValue(displayName);
  } finally {
    const restored = await request.patch(`${api}/me`, {
      headers: { Authorization: `Bearer ${token}` }, data: { displayName: user.display_name ?? '' },
    });
    expect(restored.ok()).toBeTruthy();
  }
});
