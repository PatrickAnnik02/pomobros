import common from './locales/es/common.json';
import errors from './locales/es/errors.json';
import lobby from './locales/es/lobby.json';
import room from './locales/es/room.json';

/** The `es` catalogs, one per namespace. */
export const resources = {
  es: { common, errors, lobby, room },
} as const;
