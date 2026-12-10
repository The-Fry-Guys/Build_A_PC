import type { Page } from '@playwright/test';
import { expect, openPartDetails, test } from './fixtures';

const api = '**/api/v1/**';
const member = {
  id: 'screen-user',
  email: 'screen-user@example.test',
  display_name: 'Screen Test User',
  role: 'USER' as const,
  created_at: '2026-01-01T00:00:00Z',
};
const admin = { ...member, id: 'screen-admin', email: 'screen-admin@example.test', role: 'ADMIN' as const };
const part = {
  part_id: 'screen-cpu',
  category: 'cpu',
  name: 'Screen Test CPU',
  price: 199.99,
  created_at: '2026-01-01T00:00:00Z',
};
const pageOf = <T,>(content: T[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: content.length ? 1 : 0 });

/** Mocks every screen's API dependency so these route checks need no running API or seeded database. */
async function mockScreenApi(page: Page, user = member) {
  await page.route(api, async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    if (path.endsWith('/me')) return route.fulfill({ json: user });
    if (path.endsWith('/parts/price-range')) return route.fulfill({ json: { min_price: 99.99, max_price: 399.99 } });
    if (path.endsWith('/builds/community')) return route.fulfill({ json: pageOf([
      { build_id: 'screen-build', user_id: 'another-user', author_display_name: 'Builder', name: 'Screen Test Build', budget: 800, total_price: 699.99, average_rating: 8, review_count: 1, created_at: '2026-01-01T00:00:00Z' },
    ]) });
    if (path.endsWith('/reviews')) return route.fulfill({ json: pageOf([]) });
    if (path.endsWith('/admin/users')) return route.fulfill({ json: pageOf([member]) });
    if (path.endsWith('/parts/screen-cpu')) return route.fulfill({ json: { ...part, compatibility_specifications: [] } });
    if (path.endsWith('/parts')) return route.fulfill({ json: pageOf([part]) });
    if (path.endsWith('/builds')) return route.fulfill({ json: pageOf([
      { build_id: 'screen-build', user_id: user.id, name: 'Screen Test Build', budget: 800, total_price: 699.99, created_at: '2026-01-01T00:00:00Z' },
    ]) });
    if (path.endsWith('/screen-build')) return route.fulfill({ json: {
      id: 'screen-build', name: 'Screen Test Build', budget: 800, total_price: 699.99,
      parts: [{ ...part, quantity: 1 }],
    } });
    if (path.endsWith('/compatibility/preview')) return route.fulfill({ json: { checks: [] } });
    return route.fulfill({ status: 200, json: {} });
  });
}

test('guest sign-in, callback, catalog, and legacy Explore routes render', async ({ page }) => {
  await mockScreenApi(page);
  await page.goto('/');
  await expect(page.getByRole('button', { name: 'Sign in with GitHub', exact: true })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Browse parts as a guest' })).toBeVisible();

  await page.goto('/auth');
  await expect(page.getByText('No sign-in is in progress. Return home to start again.')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Return to sign-in' })).toBeVisible();

  await page.goto('/parts');
  await expect(page.getByText('PC Parts Catalog', { exact: true })).toBeVisible();
  await expect(page.getByText('Screen Test CPU', { exact: true })).toBeVisible();
  await expect(page.getByRole('textbox', { name: 'Search parts' })).toBeVisible();

});

test('signed-in account, build, community, review, and admin screens render', async ({ page }) => {
  await mockScreenApi(page);
  await page.addInitScript(() => sessionStorage.setItem('buildapc.appJwt', 'screen-test-token'));

  await page.goto('/parts');
  const details = await openPartDetails(page, 'Screen Test CPU');
  await expect(details.getByRole('button', { name: 'Add to Build', exact: true })).toBeVisible();
  await details.getByRole('button', { name: 'Close part details', exact: true }).click();

  await page.goto('/my-build');
  await expect(page.getByText('No parts selected yet. Go to the catalog to add parts.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Set Budget' })).toBeVisible();

  await page.goto('/alex-pc');
  await expect(page).toHaveURL(/\/my-build$/);
  await expect(page.getByText('No parts selected yet. Go to the catalog to add parts.')).toBeVisible();

  await page.goto('/explore');
  await expect(page).toHaveURL(/\/parts$/);
  await expect(page.getByText('PC Parts Catalog', { exact: true })).toBeVisible();

  await page.goto('/builds');
  await expect(page.getByText('Saved Builds', { exact: true })).toBeVisible();
  await expect(page.getByText('Screen Test Build', { exact: true })).toBeVisible();
  await expect(page.getByRole('textbox', { name: 'Search builds' })).toBeVisible();

  await page.goto('/profile');
  await expect(page.getByText('Your Profile', { exact: false })).toBeVisible();
  await expect(page.getByText('screen-user@example.test', { exact: true })).toBeVisible();
  await expect(page.getByPlaceholder('Enter display name')).toHaveValue('Screen Test User');

  await page.goto('/community');
  await expect(page.getByRole('heading', { name: 'Community Builds', exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Screen Test Build', exact: true })).toBeVisible();

  await page.goto('/community/screen-build?buildName=Screen%20Test%20Build&author=Builder');
  await expect(page.getByRole('heading', { name: 'Screen Test Build', exact: true })).toBeVisible();
  await expect(page.getByText('No reviews yet. Be the first!', { exact: false })).toBeVisible();
  await expect(page.getByPlaceholder('Write your critique or suggestions...')).toBeVisible();

  // Admin access is checked from the current session, so return an admin identity here.
  await page.route(api, async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: admin });
    if (url.pathname.endsWith('/admin/users')) return route.fulfill({ json: pageOf([member]) });
    if (url.pathname.endsWith('/parts')) return route.fulfill({ json: pageOf([part]) });
    return route.fallback();
  });
  await page.goto('/admin');
  await expect(page.getByRole('heading', { name: 'Admin tools' })).toBeVisible();
  await expect(page.getByRole('textbox', { name: 'Search users' })).toBeVisible();
  await expect(page.getByText('Screen Test User', { exact: true })).toBeVisible();
});
