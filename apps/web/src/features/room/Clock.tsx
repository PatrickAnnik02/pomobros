import type { Settings, Timer } from '@pomobros/protocol';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import type { MonotonicClock } from '../../realtime/clock.ts';
import ui from '../../shared/ui/ui.module.css';
import { usePhaseLabel } from '../../shared/ui/usePhaseLabel.ts';
import { formatCountdown } from './countdown.ts';
import styles from './Clock.module.css';
import { useCountdown } from './useCountdown.ts';

interface ClockProps {
  timer: Timer;
  settings: Settings;
  clockOffsetMs: number;
  clock?: MonotonicClock;
}

/** The shared clock: the phase, the time left and the cycle. Phase changes are announced. */
export function Clock({ timer, settings, clockOffsetMs, clock }: ClockProps) {
  const { t } = useTranslation('room');
  const id = useId();
  const phaseLabel = usePhaseLabel();
  const seconds = useCountdown(timer, settings, clockOffsetMs, clock);

  let status: string;
  switch (timer.status) {
    case 'RUNNING':
      status = phaseLabel(timer.phase);
      break;
    case 'PAUSED':
      status = t('clock.paused', { phase: phaseLabel(timer.phase) });
      break;
    case 'IDLE':
      status = t('clock.idle');
      break;
    case 'FINISHED':
      status = t('clock.finished');
      break;
  }

  let cycle: string | null = null;
  if (timer.cycle !== null) {
    cycle =
      settings.targetCycles === null
        ? t('clock.cycle', { cycle: timer.cycle })
        : t('clock.cycleOf', { cycle: timer.cycle, total: settings.targetCycles });
  } else if (settings.targetCycles !== null) {
    cycle = t('clock.target', { count: settings.targetCycles });
  }

  return (
    <section className={styles.clock} data-status={timer.status} aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`} className={ui.visuallyHidden}>
        {t('clock.title')}
      </h2>
      <p className={styles.status} role="status">
        {status}
      </p>
      <p className={styles.time}>{formatCountdown(seconds)}</p>
      {cycle !== null && <p className={styles.cycle}>{cycle}</p>}
    </section>
  );
}
