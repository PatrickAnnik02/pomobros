import type { Settings, Timer } from '@pomobros/protocol';
import { useCallback, useSyncExternalStore } from 'react';
import { browserClock, estimatedServerNow, type MonotonicClock } from '../../realtime/clock.ts';
import { countdownSeconds } from './countdown.ts';

/** While hidden the browser does not run animation frames, so the clock ticks every 250 ms instead. */
export const HIDDEN_TICK_MS = 250;

function subscribeToTicks(onTick: () => void): () => void {
  let frame: number | undefined;
  let interval: ReturnType<typeof setInterval> | undefined;
  const cancel = () => {
    if (frame !== undefined) cancelAnimationFrame(frame);
    clearInterval(interval);
    frame = undefined;
    interval = undefined;
  };
  const loop = () => {
    onTick();
    frame = requestAnimationFrame(loop);
  };
  const schedule = () => {
    cancel();
    if (document.hidden) interval = setInterval(onTick, HIDDEN_TICK_MS);
    else frame = requestAnimationFrame(loop);
  };
  schedule();
  document.addEventListener('visibilitychange', schedule);
  return () => {
    cancel();
    document.removeEventListener('visibilitychange', schedule);
  };
}

const noTicks = () => () => undefined;

/**
 * The seconds left, recomputed from the absolute deadline on every frame (ADR 0013: outside the
 * store). The component re-renders only when the whole second changes.
 */
export function useCountdown(
  timer: Timer,
  settings: Settings,
  clockOffsetMs: number,
  clock: MonotonicClock = browserClock,
): number {
  const running = timer.status === 'RUNNING';
  const subscribe = useCallback(
    (onTick: () => void) => (running ? subscribeToTicks(onTick) : noTicks()),
    [running],
  );
  return useSyncExternalStore(subscribe, () =>
    countdownSeconds(timer, settings, estimatedServerNow(clock, clockOffsetMs)),
  );
}
