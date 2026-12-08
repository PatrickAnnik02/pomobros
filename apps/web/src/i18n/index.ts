import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import { resources } from './resources.ts';

// The UI is in Spanish and has no literal text: every string comes from these catalogs (ADR 0016).
// Only `es` ships in the MVP; another language is one more folder under locales/.
void i18n.use(initReactI18next).init({
  lng: 'es',
  fallbackLng: 'es',
  supportedLngs: ['es'],
  ns: ['common', 'errors', 'lobby', 'room'],
  defaultNS: 'common',
  resources,
  interpolation: { escapeValue: false }, // React already escapes
  returnNull: false,
});

export default i18n;
