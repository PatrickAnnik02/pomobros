import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import ui from './ui.module.css';

/** A page that does not exist, or a room that does not (any more). */
export function NotFound({ message }: { message?: string }) {
  const { t } = useTranslation();
  return (
    <main className={ui.page}>
      <div className={ui.card}>
        <h1 className={ui.cardTitle}>{message ?? t('pageNotFound')}</h1>
        <Link className={ui.link} to="/">
          {t('backToLobby')}
        </Link>
      </div>
    </main>
  );
}
