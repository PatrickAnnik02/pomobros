import type { resources } from './resources.ts';

// Typed keys: `t('app.name')` and `t('errors:ROOM_FULL')` are checked against the `es` catalog.
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common';
    resources: (typeof resources)['es'];
  }
}
