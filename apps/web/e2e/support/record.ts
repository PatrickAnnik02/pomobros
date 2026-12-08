import type { Locator, Page } from '@playwright/test';

/** A text the element showed, and when it started to show it (Date.now() in the page). */
export interface TextChange {
  text: string;
  atMs: number;
}

type Recordings = Record<string, TextChange[]>;

interface RecordingWindow {
  e2eRecordings?: Recordings;
}

/**
 * Records every change of the element's text, with the time it happened, under `name`. The browsers
 * of a test run on the same machine, so their times are comparable.
 */
export async function recordTextChanges(element: Locator, name: string): Promise<void> {
  await element.evaluate((node, key) => {
    const page = window as RecordingWindow;
    const recordings = (page.e2eRecordings ??= {});
    const changes: TextChange[] = [];
    recordings[key] = changes;
    let last = node.textContent;
    new MutationObserver(() => {
      if (node.textContent === last) return;
      last = node.textContent;
      changes.push({ text: last, atMs: Date.now() });
    }).observe(node, { characterData: true, childList: true, subtree: true });
  }, name);
}

export async function recordedTextChanges(page: Page, name: string): Promise<TextChange[]> {
  return page.evaluate((key) => (window as RecordingWindow).e2eRecordings?.[key] ?? [], name);
}
