import { useTranslation } from 'react-i18next';
import ui from '../../shared/ui/ui.module.css';
import { CreateRoomForm } from './CreateRoomForm.tsx';
import { JoinByCodeForm } from './JoinByCodeForm.tsx';
import styles from './LobbyPage.module.css';

/** Entry point without an account: create a room or join one by code or link (SPEC §1.3). */
export function LobbyPage() {
  const { t } = useTranslation();
  return (
    <main className={ui.page}>
      <header className={styles.header}>
        <h1 className={styles.title}>{t('app.name')}</h1>
        <p className={styles.tagline}>{t('app.tagline')}</p>
      </header>
      <div className={styles.columns}>
        <CreateRoomForm />
        <JoinByCodeForm />
      </div>
    </main>
  );
}
