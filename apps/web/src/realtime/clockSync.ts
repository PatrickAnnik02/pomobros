import type { MonotonicClock } from './clock.ts';

// Clock offset estimation (SPEC §5.1): a simplified NTP over the STOMP connection.

export interface ClockSample {
  rttMs: number;
  offsetMs: number;
}

export const SAMPLES_PER_ROUND = 5;
export const SAMPLE_SPACING_MS = 200;
/** Samples slower than this are discarded: their error (up to rtt / 2) is too large. */
export const MAX_RTT_MS = 1000;
export const RESAMPLE_EVERY_MS = 5 * 60 * 1000;

/** One sample from a ping sent at t0, its pong received at t3 and the server time in the pong. */
export function sampleOf(t0: number, t3: number, serverTimeMs: number): ClockSample {
  return { rttMs: t3 - t0, offsetMs: serverTimeMs - (t0 + t3) / 2 };
}

/** The sample with the smallest round trip, which has the smallest error; null if none is usable. */
export function bestSample(samples: readonly ClockSample[]): ClockSample | null {
  let best: ClockSample | null = null;
  for (const sample of samples) {
    if (sample.rttMs < 0 || sample.rttMs > MAX_RTT_MS) continue;
    if (best === null || sample.rttMs < best.rttMs) best = sample;
  }
  return best;
}

export interface ClockSyncOptions {
  clock: MonotonicClock;
  sendPing(pingId: number): void;
  onOffset(offsetMs: number): void;
}

/**
 * Runs sampling rounds: five pings 200 ms apart, keeping the sample with the smallest RTT, and a new
 * round every 5 minutes or when asked (reconnection, tab back in the foreground). Until the first
 * round ends, each better sample is reported at once, so the clock does not wait a second to be right.
 */
export class ClockSync {
  private readonly options: ClockSyncOptions;
  private readonly pending = new Map<number, number>();
  private samples: ClockSample[] = [];
  private nextPingId = 1;
  private hasOffset = false;
  private timers: ReturnType<typeof setTimeout>[] = [];
  private resampleTimer: ReturnType<typeof setInterval> | undefined;

  constructor(options: ClockSyncOptions) {
    this.options = options;
  }

  /** Starts a round now and schedules one every 5 minutes. */
  start(): void {
    this.stop();
    this.resampleTimer = setInterval(() => {
      this.resample();
    }, RESAMPLE_EVERY_MS);
    this.resample();
  }

  /** Starts a new round, dropping the one in progress. */
  resample(): void {
    this.clearRound();
    this.ping();
    for (let i = 1; i < SAMPLES_PER_ROUND; i++) {
      this.timers.push(
        setTimeout(() => {
          this.ping();
        }, i * SAMPLE_SPACING_MS),
      );
    }
    // The round ends when the last pong could still be useful.
    this.timers.push(
      setTimeout(
        () => {
          this.finishRound();
        },
        (SAMPLES_PER_ROUND - 1) * SAMPLE_SPACING_MS + MAX_RTT_MS,
      ),
    );
  }

  handlePong(pingId: number, serverTimeMs: number): void {
    const t0 = this.pending.get(pingId);
    if (t0 === undefined) return; // from a dropped round, or not ours
    this.pending.delete(pingId);
    this.samples.push(sampleOf(t0, this.options.clock.now(), serverTimeMs));
    if (!this.hasOffset) this.report();
    if (this.samples.length === SAMPLES_PER_ROUND) this.finishRound();
  }

  stop(): void {
    this.clearRound();
    if (this.resampleTimer !== undefined) clearInterval(this.resampleTimer);
    this.resampleTimer = undefined;
  }

  private ping(): void {
    const pingId = this.nextPingId++;
    this.pending.set(pingId, this.options.clock.now());
    this.options.sendPing(pingId);
  }

  private finishRound(): void {
    this.report();
    this.clearRound();
  }

  private report(): void {
    const best = bestSample(this.samples);
    if (best === null) return;
    this.hasOffset = true;
    this.options.onOffset(best.offsetMs);
  }

  private clearRound(): void {
    for (const timer of this.timers) clearTimeout(timer);
    this.timers = [];
    this.pending.clear();
    this.samples = [];
  }
}
