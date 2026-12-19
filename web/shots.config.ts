import { defineConfig, devices } from '@playwright/test'
// Screenshot capture against the running stack: no webServer, so nothing is started or reset.
export default defineConfig({
  testDir: '.', testMatch: 'e2e-shots.spec.ts', workers: 1, reporter: 'list',
  expect: { timeout: 30_000 },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
})
