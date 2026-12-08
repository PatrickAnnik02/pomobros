import { t } from './support/i18n.ts';
import { createRoom, expect, joinByLink, test } from './support/room.ts';

const CALL_HOST = 'meet.example.com';
const CALL_URL = `https://${CALL_HOST}/abc-defg-hij`;

test('the room link opens in a new tab, without opener, only after confirming', async ({
  page,
  newPerson,
}) => {
  const link = await createRoom(page, 'Ana', { externalLink: CALL_URL });
  const guest = await newPerson();
  // The call is answered here: the test does not leave the machine.
  await guest
    .context()
    .route(`https://${CALL_HOST}/**`, (route) =>
      route.fulfill({ contentType: 'text/plain', body: 'call' }),
    );
  await joinByLink(guest, link, 'Beto');

  const open = guest.getByRole('button', { name: t('room:link.open', { host: CALL_HOST }) });
  const dialog = guest.getByRole('dialog', { name: t('room:link.confirmTitle') });

  // The confirmation shows where the link goes; cancelling opens nothing.
  await open.click();
  await expect(dialog).toContainText(CALL_HOST);
  await expect(dialog).toContainText(CALL_URL);
  await dialog.getByRole('button', { name: t('room:link.cancel') }).click();
  await expect(dialog).toBeHidden();

  await open.click();
  const popupOpened = guest.waitForEvent('popup');
  await dialog.getByRole('link', { name: t('room:link.continue') }).click();
  const popup = await popupOpened;
  await expect(popup).toHaveURL(CALL_URL);
  expect(await popup.evaluate(() => window.opener as unknown)).toBeNull();
  await expect(dialog).toBeHidden();
  await expect(guest.getByRole('heading', { level: 1 })).toBeVisible();
});
