import type { ExternalLink } from '@pomobros/protocol';
import { useId, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import ui from '../../shared/ui/ui.module.css';
import styles from './ExternalLinkButton.module.css';

/** The full host in ASCII (Punycode for IDN), as the URL parser gives it; the URL comes normalized. */
function asciiHostOf(url: string): string {
  try {
    return new URL(url).hostname;
  } catch {
    return url;
  }
}

/**
 * The room's call or document link (SPEC §5.5): a button with the domain, and a confirmation that
 * shows the full ASCII host and the URL before opening it in a new tab without an opener.
 */
export function ExternalLinkButton({ link }: { link: ExternalLink }) {
  const { t } = useTranslation('room');
  const id = useId();
  const dialog = useRef<HTMLDialogElement>(null);
  const close = () => {
    dialog.current?.close();
  };

  return (
    <>
      <button
        className={ui.buttonSecondary}
        type="button"
        aria-haspopup="dialog"
        onClick={() => {
          dialog.current?.showModal();
        }}
      >
        {t('link.open', { host: link.displayHost })}
      </button>
      <dialog ref={dialog} className={styles.dialog} aria-labelledby={`${id}-title`}>
        <h2 id={`${id}-title`} className={ui.cardTitle}>
          {t('link.confirmTitle')}
        </h2>
        <p className={styles.text}>{t('link.confirmText')}</p>
        <p className={styles.host}>{asciiHostOf(link.url)}</p>
        <p className={styles.url}>{link.url}</p>
        <div className={ui.actions}>
          <button className={ui.buttonSecondary} type="button" onClick={close}>
            {t('link.cancel')}
          </button>
          <a
            className={ui.button}
            href={link.url}
            target="_blank"
            rel="noopener noreferrer"
            onClick={close}
          >
            {t('link.continue')}
          </a>
        </div>
      </dialog>
    </>
  );
}
