import { useTranslation } from 'react-i18next';
import styles from './App.module.css';

/** Application shell. The lobby and the room view arrive with the first feature (SPEC §8). */
export function App() {
  const { t } = useTranslation();
  return (
    <main className={styles.shell}>
      <h1 className={styles.title}>{t('app.name')}</h1>
      <p className={styles.tagline}>{t('app.tagline')}</p>
      <p className={styles.status}>{t('app.status')}</p>
    </main>
  );
}
