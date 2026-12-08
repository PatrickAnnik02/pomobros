import type { ErrorCode } from '@pomobros/protocol';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useStore } from 'zustand';
import type { MonotonicClock } from '../../realtime/clock.ts';
import type { CreateStompClient } from '../../realtime/RoomConnection.ts';
import ui from '../../shared/ui/ui.module.css';
import { Clock } from './Clock.tsx';
import { ExternalLinkButton } from './ExternalLinkButton.tsx';
import { HostControls } from './HostControls.tsx';
import { ParticipantList } from './ParticipantList.tsx';
import styles from './RoomView.module.css';
import { ShareRoom } from './ShareRoom.tsx';
import { useRoomConnection } from './useRoomConnection.ts';

interface RoomViewProps {
  roomId: string;
  token: string;
  onCredentialsRejected: (code: ErrorCode) => void;
  createClient?: CreateStompClient;
  clock?: MonotonicClock;
}

/** The room once inside: the shared clock, the host's controls, the participants and the link. */
export function RoomView({
  roomId,
  token,
  onCredentialsRejected,
  createClient,
  clock,
}: RoomViewProps) {
  const { t } = useTranslation(['room', 'common', 'errors']);
  const { store, send } = useRoomConnection({
    roomId,
    token,
    onCredentialsRejected,
    createClient,
  });
  const room = useStore(store, (state) => state.room.room);
  const connection = useStore(store, (state) => state.connection);
  const failure = useStore(store, (state) => state.failure);
  const rejection = useStore(store, (state) => state.rejection);
  const clockOffsetMs = useStore(store, (state) => state.clockOffsetMs);
  const dismissRejection = useStore(store, (state) => state.dismissRejection);

  if (failure !== null) {
    return (
      <main className={ui.page}>
        <div className={ui.card}>
          <p role="alert" className={ui.alert}>
            {t(`errors:${failure}`)}
          </p>
          <Link className={ui.link} to="/">
            {t('common:backToLobby')}
          </Link>
        </div>
      </main>
    );
  }

  if (room === null) {
    return (
      <main className={ui.page}>
        <p role="status">{t('connecting')}</p>
      </main>
    );
  }

  const { timer } = room.modeState;
  const isHost = room.hostId === room.you.participantId;

  return (
    <main className={ui.page}>
      <header className={styles.header}>
        <h1 className={styles.title}>{t('title', { code: room.code })}</h1>
        <ShareRoom code={room.code} />
      </header>
      {connection !== 'connected' && (
        <p role="status" className={ui.alert}>
          {t('reconnecting')}
        </p>
      )}
      {rejection !== null && (
        <div role="alert" className={styles.rejection}>
          <span>{t(`errors:${rejection.code}`)}</span>
          <button className={ui.buttonSecondary} type="button" onClick={dismissRejection}>
            {t('dismiss')}
          </button>
        </div>
      )}
      <div className={styles.layout}>
        <div className={styles.main}>
          <Clock
            timer={timer}
            settings={room.settings}
            clockOffsetMs={clockOffsetMs}
            {...(clock === undefined ? {} : { clock })}
          />
          <HostControls
            timer={timer}
            strict={room.settings.strict}
            isHost={isHost}
            connected={connection === 'connected'}
            send={send}
          />
        </div>
        <aside className={styles.aside}>
          {room.settings.externalLink !== null && (
            <ExternalLinkButton link={room.settings.externalLink} />
          )}
          <ParticipantList
            participants={room.participants}
            hostId={room.hostId}
            youId={room.you.participantId}
          />
        </aside>
      </div>
    </main>
  );
}
