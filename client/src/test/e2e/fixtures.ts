import { expect, test as base } from '@playwright/test';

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

export { expect } from '@playwright/test';
