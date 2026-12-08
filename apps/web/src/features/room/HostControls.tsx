import type { Timer } from '@pomobros/protocol';
import { useTranslation } from 'react-i18next';
import type { CommandName, CommandPayload } from '../../realtime/RoomConnection.ts';
import ui from '../../shared/ui/ui.module.css';

export type SendCommand = <K extends CommandName>(name: K, payload: CommandPayload<K>) => unknown;

interface HostControlsProps {
  timer: Timer;
  strict: boolean;
  isHost: boolean;
  /** Commands are not queued while disconnected, so the controls are disabled (SPEC §5.4). */
  connected: boolean;
  send: SendCommand;
}

/** The host's buttons for the current timer state (SPEC §3.3); the others only see who controls it. */
export function HostControls({ timer, strict, isHost, connected, send }: HostControlsProps) {
  const { t } = useTranslation('room');
  if (!isHost) return <p className={ui.hint}>{t('controls.onlyHost')}</p>;

  const disabled = !connected;
  // In a strict focus the server rejects pause and skip (NOT_ALLOWED_IN_STRICT_FOCUS).
  const strictFocus = strict && timer.status === 'RUNNING' && timer.phase === 'FOCUS';

  return (
    <div className={ui.field}>
      <div className={ui.actions} role="group" aria-label={t('controls.label')}>
        {timer.status === 'IDLE' && (
          <button
            className={ui.button}
            type="button"
            disabled={disabled}
            onClick={() => send('timer.start', {})}
          >
            {t('controls.start')}
          </button>
        )}
        {timer.status === 'RUNNING' && (
          <>
            <button
              className={ui.button}
              type="button"
              disabled={disabled || strictFocus}
              onClick={() => send('timer.pause', {})}
            >
              {t('controls.pause')}
            </button>
            <button
              className={ui.buttonSecondary}
              type="button"
              disabled={disabled || strictFocus}
              onClick={() => send('timer.skip', { expectedPhaseSeq: timer.phaseSeq })}
            >
              {t('controls.skip')}
            </button>
          </>
        )}
        {timer.status === 'PAUSED' && (
          <button
            className={ui.button}
            type="button"
            disabled={disabled}
            onClick={() => send('timer.resume', {})}
          >
            {t('controls.resume')}
          </button>
        )}
        {(timer.status === 'RUNNING' || timer.status === 'PAUSED') && (
          <button
            className={ui.buttonSecondary}
            type="button"
            disabled={disabled}
            onClick={() => send('timer.stop', {})}
          >
            {t('controls.stop')}
          </button>
        )}
        {timer.status === 'FINISHED' && (
          <button
            className={ui.button}
            type="button"
            disabled={disabled}
            onClick={() => send('timer.reset', {})}
          >
            {t('controls.reset')}
          </button>
        )}
      </div>
      {strictFocus && <p className={ui.hint}>{t('controls.strictFocus')}</p>}
    </div>
  );
}
