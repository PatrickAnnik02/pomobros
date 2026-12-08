import { existsSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { defineConfig, devices } from '@playwright/test';

// E2E tests (SPEC §7.1): browser contexts against the real server. They run on the single jar, as
// in production: the SPA, /api and /ws on one origin (ADR 0015). `make e2e` builds it with the SPA
// in mode `e2e`, which accepts durations in seconds, and Playwright starts it with the server's
// `e2e` profile.

/** The port of the server's `e2e` profile (application-e2e.yml), apart from `make dev` (:8080). */
const PORT = 8090;
const BASE_URL = `http://localhost:${String(PORT)}`;
const CI = process.env.CI !== undefined;

function serverJar(): string {
  const target = join(import.meta.dirname, '..', 'server', 'target');
  const jars = existsSync(target)
    ? readdirSync(target).filter((file) => /^pomobros-server-.+\.jar$/.test(file))
    : [];
  const [jar] = jars;
  if (jar === undefined || jars.length > 1) {
    throw new Error(
      `Expected one pomobros-server jar in ${target}, found ${String(jars.length)}. ` +
        'Run `make e2e`, which builds it.',
    );
  }
  return join(target, jar);
}

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: CI,
  // No retries: a scenario that only passes on a second try is a bug to fix, not to hide.
  retries: 0,
  reporter: CI
    ? [['github'], ['html', { open: 'never' }]]
    : [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: BASE_URL,
    trace: 'retain-on-failure',
    video: 'retain-on-failure',
  },
  // Contexts that a test opens with browser.newContext() get the same options as its project.
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    { name: 'webkit', use: { ...devices['Desktop Safari'] } },
    { name: 'mobile', use: { ...devices['iPhone 15'] } },
  ],
  webServer: {
    command: `java -jar "${serverJar()}" --spring.profiles.active=e2e`,
    url: `${BASE_URL}/`,
    reuseExistingServer: false,
    timeout: 120_000,
    // The server's log goes to the output in CI, where it helps read a failure.
    stdout: CI ? 'pipe' : 'ignore',
    gracefulShutdown: { signal: 'SIGTERM', timeout: 10_000 },
  },
});
