import common from './locales/es/common.json' with { type: 'json' };
import errors from './locales/es/errors.json' with { type: 'json' };
import lobby from './locales/es/lobby.json' with { type: 'json' };
import room from './locales/es/room.json' with { type: 'json' };

/** The `es` catalogs, one per namespace. */
export const resources = {
  es: { common, errors, lobby, room },
} as const;
