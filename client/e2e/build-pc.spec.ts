import { test, expect } from '@playwright/test';

test.describe('PRD-2: Build PCs', () => {
    test('logged-in user can view parts and construct a PC', async ({ page }) => {
        await page.goto('/');
        // TODO: call your existing E2E sign-in helper here

        await page.getByRole('link', { name: 'Parts' }).click();
        await expect(page).toHaveURL(/\/parts/);

        const addButton = page.getByRole('button', { name: /add/i }).first();
        await expect(addButton).toBeVisible();
        await addButton.click();

        await page.getByRole('link', { name: 'My Build' }).click();
        await expect(page).toHaveURL(/\/alex-pc/);
        await expect(page.getByText(/total/i)).toBeVisible();
    });
});