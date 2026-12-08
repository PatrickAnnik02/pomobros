import type { Participant } from '@pomobros/protocol';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import ui from '../../shared/ui/ui.module.css';
import styles from './ParticipantList.module.css';

interface ParticipantListProps {
  participants: readonly Participant[];
  hostId: string;
  youId: string;
}

export function ParticipantList({ participants, hostId, youId }: ParticipantListProps) {
  const { t } = useTranslation('room');
  const id = useId();
  return (
    <section className={ui.card} aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`} className={ui.cardTitle}>
        {t('participants.title', { count: participants.length })}
      </h2>
      <ul className={styles.list}>
        {participants.map((participant) => (
          <li key={participant.participantId} className={styles.item}>
            <span>{participant.nickname}</span>
            {participant.participantId === youId && (
              <span className={styles.you}>{t('participants.you')}</span>
            )}
            {participant.participantId === hostId && (
              <span className={styles.badge}>{t('participants.host')}</span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
