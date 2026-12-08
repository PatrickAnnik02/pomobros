import type { Phase } from '@pomobros/protocol';
import { useTranslation } from 'react-i18next';

/** The name of each phase. Literal keys, so the key check sees every one of them. */
export function usePhaseLabel(): (phase: Phase) => string {
  const { t } = useTranslation();
  return (phase) => {
    switch (phase) {
      case 'PLANNING':
        return t('phase.PLANNING');
      case 'FOCUS':
        return t('phase.FOCUS');
      case 'SHORT_BREAK':
        return t('phase.SHORT_BREAK');
      case 'LONG_BREAK':
        return t('phase.LONG_BREAK');
    }
  };
}
