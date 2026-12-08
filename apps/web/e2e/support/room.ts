import { test as base, expect, type BrowserContext, type Page } from '@playwright/test';
import { t } from './i18n.ts';

/**
 * `newPerson()` opens a page in a new browser context: another person, with their own storage and
 * identity. The context gets the project's options (device, base URL) and closes with the test.
 */
export const test = base.extend<{ newPerson: () => Promise<Page> }>({
  newPerson: async ({ browser }, use) => {
    const contexts: BrowserContext[] = [];
    await use(async () => {
      const context = await browser.newContext();
      contexts.push(context);
      return context.newPage();
    });
    await Promise.all(contexts.map((context) => context.close()));
  },
});

export { expect };

type PlanningSeconds = 0 | 30 | 60 | 90;

export interface RoomOptions {
  planningSeconds?: PlanningSeconds;
  focusSeconds?: number;
  shortBreakSeconds?: number;
  externalLink?: string;
}

function planningLabel(seconds: PlanningSeconds): string {
  return seconds === 0
    ? t('lobby:create.planningNone')
    : t('lobby:create.planningSeconds', { count: seconds });
}

/** The durations are entered in minutes; the E2E build accepts fractions down to 1 s. */
const minutes = (seconds: number) => String(seconds / 60);

/** Creates a room from the lobby and waits inside it as host. Returns the room's link. */
export async function createRoom(
  page: Page,
  nickname: string,
  options: RoomOptions = {},
): Promise<string> {
  await page.goto('/');
  const form = page.getByRole('region', { name: t('lobby:create.title') });
  await form.getByLabel(t('lobby:nickname'), { exact: true }).fill(nickname);
  if (options.planningSeconds !== undefined) {
    await form
      .getByLabel(t('lobby:create.planning'), { exact: true })
      .selectOption({ label: planningLabel(options.planningSeconds) });
  }
  if (options.focusSeconds !== undefined) {
    await form
      .getByLabel(t('lobby:create.focus'), { exact: true })
      .fill(minutes(options.focusSeconds));
  }
  if (options.shortBreakSeconds !== undefined) {
    await form
      .getByLabel(t('lobby:create.shortBreak'), { exact: true })
      .fill(minutes(options.shortBreakSeconds));
  }
  if (options.externalLink !== undefined) {
    await form
      .getByLabel(t('lobby:create.externalLink'), { exact: true })
      .fill(options.externalLink);
  }
  await form.getByRole('button', { name: t('lobby:create.submit') }).click();
  await expect(page).toHaveURL(/\/r\/[^/]+$/);
  await expect(clockOf(page)).toBeVisible();
  return page.url();
}

/** Fills the join form of the room page this page is on, and waits inside the room. */
export async function joinFromRoomPage(page: Page, nickname: string): Promise<void> {
  await page.getByLabel(t('lobby:nickname'), { exact: true }).fill(nickname);
  await page.getByRole('button', { name: t('lobby:join.submit') }).click();
  await expect(clockOf(page)).toBeVisible();
}

/** Opens a room's link and joins it with the nickname. */
export async function joinByLink(page: Page, link: string, nickname: string): Promise<void> {
  await page.goto(link);
  await joinFromRoomPage(page, nickname);
}

export const codeOf = (link: string) => new URL(link).pathname.split('/').at(-1) ?? '';

export const clockOf = (page: Page) => page.getByRole('region', { name: t('room:clock.title') });

export const clockStatusOf = (page: Page) => clockOf(page).getByRole('status');

export const clockTimeOf = (page: Page) => clockOf(page).getByText(/^\d{2}:\d{2}$/);

export const participantsTitle = (count: number) => t('room:participants.title', { count });

export async function start(page: Page): Promise<void> {
  await page.getByRole('button', { name: t('room:controls.start') }).click();
}
