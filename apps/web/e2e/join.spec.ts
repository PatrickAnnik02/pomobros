import { t } from './support/i18n.ts';
import {
  codeOf,
  createRoom,
  expect,
  joinFromRoomPage,
  participantsTitle,
  test,
} from './support/room.ts';

test('a person joins by the shared link and both see each other', async ({ page, newPerson }) => {
  const link = await createRoom(page, 'Ana');
  const code = codeOf(link);
  await expect(
    page.getByRole('heading', { level: 1, name: t('room:title', { code }) }),
  ).toBeVisible();
  await expect(page.getByRole('heading', { name: participantsTitle(1) })).toBeVisible();

  const guest = await newPerson();
  await guest.goto(link);
  const preview = guest.getByRole('region', { name: t('lobby:join.title', { code }) });
  await expect(preview).toContainText(t('lobby:join.participants', { count: 1, capacity: 16 }));
  await expect(preview).toContainText(t('lobby:join.idle'));
  await joinFromRoomPage(guest, 'Beto');

  for (const person of [page, guest]) {
    await expect(person.getByRole('heading', { name: participantsTitle(2) })).toBeVisible();
    await expect(person.getByRole('listitem').filter({ hasText: 'Ana' })).toContainText(
      t('room:participants.host'),
    );
    await expect(person.getByRole('listitem').filter({ hasText: 'Beto' })).not.toContainText(
      t('room:participants.host'),
    );
  }
  await expect(page.getByRole('listitem').filter({ hasText: 'Ana' })).toContainText(
    t('room:participants.you'),
  );
  await expect(guest.getByRole('listitem').filter({ hasText: 'Beto' })).toContainText(
    t('room:participants.you'),
  );

  // Only the host controls the clock.
  await expect(page.getByRole('button', { name: t('room:controls.start') })).toBeVisible();
  await expect(guest.getByRole('button', { name: t('room:controls.start') })).toHaveCount(0);
  await expect(guest.getByText(t('room:controls.onlyHost'))).toBeVisible();
});

test('a person joins by typing the code in the lobby', async ({ page, newPerson }) => {
  const link = await createRoom(page, 'Ana');
  const code = codeOf(link);

  const guest = await newPerson();
  await guest.goto('/');
  const form = guest.getByRole('region', { name: t('lobby:joinByCode.title') });
  // Typed loosely: the server normalizes the code (SPEC §3.2).
  await form.getByLabel(t('lobby:joinByCode.code'), { exact: true }).fill(code.toLowerCase());
  await form.getByRole('button', { name: t('lobby:joinByCode.submit') }).click();
  await expect(guest.getByRole('region', { name: t('lobby:join.title', { code }) })).toBeVisible();
  await joinFromRoomPage(guest, 'Beto');

  await expect(page.getByRole('heading', { name: participantsTitle(2) })).toBeVisible();
});
