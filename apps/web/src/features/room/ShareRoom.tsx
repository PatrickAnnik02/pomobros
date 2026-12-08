import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import ui from '../../shared/ui/ui.module.css';
import styles from './ShareRoom.module.css';

type CopyState = 'idle' | 'copied' | 'failed';

/** The room code and a button to copy the link to share; the link is on this page's own origin. */
export function ShareRoom({ code }: { code: string }) {
  const { t } = useTranslation('room');
  const [copy, setCopy] = useState<CopyState>('idle');
  const url = `${window.location.origin}/r/${code}`;

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(url);
      setCopy('copied');
    } catch {
      setCopy('failed'); // no clipboard (an insecure origin, a denied permission): show the link
    }
  };

  return (
    <div className={styles.share}>
      <p className={styles.code}>
        {t('share.code')} <strong className={styles.value}>{code}</strong>
      </p>
      <button className={ui.buttonSecondary} type="button" onClick={() => void copyLink()}>
        {t('share.copy')}
      </button>
      <p className={ui.hint} role="status">
        {copy === 'copied' && t('share.copied')}
        {copy === 'failed' && t('share.copyFailed', { url })}
      </p>
    </div>
  );
}
