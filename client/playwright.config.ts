import { defineConfig, devices } from '@playwright/test';

/** Runs admin acceptance and OAuth popup checks without contacting providers. */
export default defineConfig({
  testDir: './src/test/e2e',
  fullyParallel: false,
  timeout: 120_000,
  expect: { timeout: 10_000 },
  use: { baseURL: 'http://localhost:8081', trace: 'retain-on-failure' },
  projects: [
    { name: 'chromium', testMatch: '**/*.spec.ts', use: { ...devices['Desktop Chrome'] } },
    {
      name: 'mobile-chromium',
      testMatch: '**/screens.spec.ts',
      use: { ...devices['Pixel 7'] },
    },
  ],
  webServer: {
    // Development dotenv modules can override the explicit test API URL in SDK 58.
    command: 'npx expo start --web --port 8081 --no-dev --clear',
    url: 'http://localhost:8081',
    reuseExistingServer: false,
    timeout: 120_000,
    env: {
      EXPO_NO_DOTENV: '1',
      EXPO_PUBLIC_API_URL: 'http://127.0.0.1:8080/api/v1',
      EXPO_PUBLIC_GITHUB_WEB_CLIENT_ID: 'e2e-public-github-client',
      CI: '1',
    },
  },
});
