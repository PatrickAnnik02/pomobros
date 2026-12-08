import { t } from './support/i18n.ts';
import { recordedTextChanges, recordTextChanges } from './support/record.ts';
import {
  clockOf,
  clockStatusOf,
  clockTimeOf,
  createRoom,
  expect,
  joinByLink,
  start,
  test,
} from './support/room.ts';

/**
 * How far apart two browsers may start showing the same second. Both count down from the same
 * absolute deadline (SPEC §5.1) and redraw on every animation frame, so locally they differ by a few
 * frames; the margin absorbs a loaded CI runner.
 */
const MAX_SKEW_MS = 100;
const TICKS = 4;

test('two people see the same second of the shared clock', async ({ page, newPerson }) => {
  const link = await createRoom(page, 'Ana');
  const guest = await newPerson();
  await joinByLink(guest, link, 'Beto');

  await start(page);
  for (const person of [page, guest]) {
    await expect(clockStatusOf(person)).toHaveText(t('phase.PLANNING'));
  }
  await Promise.all([page, guest].map((person) => recordTextChanges(clockTimeOf(person), 'time')));
  for (const person of [page, guest]) {
    await expect
      .poll(async () => (await recordedTextChanges(person, 'time')).length, { timeout: 10_000 })
      .toBeGreaterThanOrEqual(TICKS);
  }

  const [hostTicks, guestTicks] = await Promise.all(
    [page, guest].map((person) => recordedTextChanges(person, 'time')),
  );
  const skews = (hostTicks ?? []).flatMap(({ text, atMs }) => {
    const other = guestTicks?.find((tick) => tick.text === text);
    return other === undefined ? [] : [Math.abs(atMs - other.atMs)];
  });
  test.info().annotations.push({ type: 'skew (ms)', description: skews.join(', ') });
  expect(skews.length).toBeGreaterThanOrEqual(TICKS - 1);
  expect(Math.max(...skews)).toBeLessThanOrEqual(MAX_SKEW_MS);
});

test('a room without micro-goal goes from focus to break and back to focus, with no planning', async ({
  page,
  newPerson,
}) => {
  const link = await createRoom(page, 'Ana', {
    planningSeconds: 0,
    focusSeconds: 2,
    shortBreakSeconds: 2,
  });
  const guest = await newPerson();
  await joinByLink(guest, link, 'Beto');
  // Before starting, the clock shows the length of the first phase: the focus.
  await expect(clockTimeOf(guest)).toHaveText('00:02');

  await Promise.all(
    [page, guest].map((person) => recordTextChanges(clockStatusOf(person), 'status')),
  );
  await start(page);

  // The phases change by themselves: nobody touches the clock after starting it.
  for (const person of [page, guest]) {
    await expect(clockOf(person)).toContainText(t('room:clock.cycle', { cycle: 2 }), {
      timeout: 10_000,
    });
    const statuses = (await recordedTextChanges(person, 'status')).map(({ text }) => text);
    expect(statuses.slice(0, 3)).toEqual([
      t('phase.FOCUS'),
      t('phase.SHORT_BREAK'),
      t('phase.FOCUS'),
    ]);
    expect(statuses).not.toContain(t('phase.PLANNING'));
  }
});
