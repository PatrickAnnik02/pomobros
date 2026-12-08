import i18next from 'i18next';
import { resources } from '../../src/i18n/resources.ts';

// The tests find the UI by the texts of the app's own `es` catalog, with the same typed keys: a
// renamed key fails to compile, and rewording a text does not break a test.
const i18n = i18next.createInstance();
await i18n.init({
  lng: 'es',
  ns: ['common', 'errors', 'lobby', 'room'],
  defaultNS: 'common',
  resources,
  interpolation: { escapeValue: false },
  returnNull: false,
});

export const t = i18n.t.bind(i18n);
