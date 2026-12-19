import { defineConfig, devices } from '@playwright/test'

/**
 * End-to-end tests against the real stack: MySQL, the Spring Boot backend and the Vite app.
 *
 * By default Playwright starts the stack itself with ../start.sh --reset, which WIPES the demo database,
 * and forces the scripted agent (no Claude calls) so every run is deterministic. To test a stack that is
 * already running instead, set E2E_BASE_URL (for example http://localhost:3000 for ./start.sh --docker);
 * it must run the scripted agent with NEGOTIATION_MODE=simulated and AUTH_DEV_HEADER=true too.
 */
const external = process.env.E2E_BASE_URL

export default defineConfig({
  testDir: './e2e',
  // The agent runs one request at a time and every spec shares one database, so run serially.
  workers: 1,
  fullyParallel: false,
  timeout: 120_000,
  expect: { timeout: 30_000 },
  retries: process.env.CI ? 1 : 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: external ?? 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: external
    ? undefined
    : {
        command: '../start.sh --reset --no-open',
        url: 'http://localhost:5173',
        reuseExistingServer: false,
        timeout: 600_000,
        stdout: 'pipe',
        // No LLM settings = scripted agent. Simulated suppliers answer offers at once (the supplier inbox
        // spec switches nothing; it answers through the API). Fast carrier so orders reach "delivered" quickly.
        env: {
          ANTHROPIC_API_KEY: '',
          LLM_BASE_URL: '',
          LLM_AUTH_TOKEN: '',
          // Catalog suppliers only, so results are fixed and no Crustdata credits are spent
          CRUSTDATA_API_KEY: '',
          CRUSTDATA_SNAPSHOTS: 'false',
          NEGOTIATION_MODE: 'simulated',
          MAIL_ENABLED: 'false',
          SHIPMENT_STEP_MS: '1500',
          // Lets the API helpers sign calls in with X-User-Id. The UI tests sign in with a password.
          AUTH_DEV_HEADER: 'true',
        },
        // SIGTERM lets start.sh stop the backend, the web app and MySQL cleanly.
        gracefulShutdown: { signal: 'SIGTERM', timeout: 15_000 },
      },
})
