/** A monotonic clock in epoch milliseconds (SPEC §5.1): unaffected by changes to the system clock. */
export interface MonotonicClock {
  now(): number;
}

export const browserClock: MonotonicClock = {
  now: () => performance.timeOrigin + performance.now(),
};

/** Server time as this client estimates it: the monotonic clock plus the estimated offset. */
export function estimatedServerNow(clock: MonotonicClock, offsetMs: number): number {
  return clock.now() + offsetMs;
}
