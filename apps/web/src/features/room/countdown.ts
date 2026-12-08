import type { Settings, Timer } from '@pomobros/protocol';

/**
 * Whole seconds to show for the timer at the given server time (SPEC §5.1). A running phase counts
 * down from its absolute deadline and stops at 0: the client waits for the server to change the
 * phase. An idle timer shows the length of the first phase.
 */
export function countdownSeconds(timer: Timer, settings: Settings, serverNowMs: number): number {
  switch (timer.status) {
    case 'RUNNING':
      return Math.max(0, Math.ceil((timer.endsAtMs - serverNowMs) / 1000));
    case 'PAUSED':
      return Math.ceil(timer.remainingMs / 1000);
    case 'IDLE':
      return Math.ceil((settings.planningMs > 0 ? settings.planningMs : settings.focusMs) / 1000);
    case 'FINISHED':
      return 0;
  }
}

/** mm:ss; minutes are not capped at 59, since a phase lasts 90 minutes at most. */
export function formatCountdown(totalSeconds: number): string {
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
}
