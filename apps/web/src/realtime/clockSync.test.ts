import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  bestSample,
  ClockSync,
  MAX_RTT_MS,
  RESAMPLE_EVERY_MS,
  SAMPLE_SPACING_MS,
  sampleOf,
} from './clockSync.ts';

describe('clock samples (SPEC §5.1)', () => {
  it('offset_isServerTimeMinusTheMidpointOfTheRoundTrip', () => {
    // Ping at 1000, pong at 1100, the server answered at 5050: it is 4000 ms ahead.
    expect(sampleOf(1000, 1100, 5050)).toEqual({ rttMs: 100, offsetMs: 4000 });
  });

  it('bestSample_isTheOneWithTheSmallestRoundTrip', () => {
    const samples = [
      { rttMs: 80, offsetMs: 10 },
      { rttMs: 20, offsetMs: 12 },
      { rttMs: 50, offsetMs: 30 },
    ];

    expect(bestSample(samples)).toEqual({ rttMs: 20, offsetMs: 12 });
  });

  it('slowSamples_areDiscarded', () => {
    expect(bestSample([{ rttMs: MAX_RTT_MS + 1, offsetMs: 0 }])).toBeNull();
    expect(bestSample([{ rttMs: MAX_RTT_MS, offsetMs: 7 }])).toEqual({
      rttMs: MAX_RTT_MS,
      offsetMs: 7,
    });
  });

  it('noSamples_giveNoEstimate', () => {
    expect(bestSample([])).toBeNull();
  });
});

describe('ClockSync', () => {
  let now: number;
  let pings: number[];
  let offsets: number[];
  let sync: ClockSync;

  beforeEach(() => {
    vi.useFakeTimers();
    now = 1_000_000;
    pings = [];
    offsets = [];
    sync = new ClockSync({
      clock: { now: () => now },
      sendPing: (pingId) => pings.push(pingId),
      onOffset: (offset) => offsets.push(offset),
    });
  });

  afterEach(() => {
    sync.stop();
    vi.useRealTimers();
  });

  const advance = (ms: number) => {
    now += ms;
    vi.advanceTimersByTime(ms);
  };

  /** Answers a ping after rttMs, with the server `ahead` ms ahead of this client. */
  const pong = (pingId: number, rttMs: number, ahead: number) => {
    const sentAt = now;
    advance(rttMs);
    sync.handlePong(pingId, sentAt + rttMs / 2 + ahead);
  };

  it('round_sendsFivePings200MsApart', () => {
    sync.start();
    expect(pings).toEqual([1]);

    advance(SAMPLE_SPACING_MS * 4);
    expect(pings).toEqual([1, 2, 3, 4, 5]);
  });

  it('firstRound_reportsTheFirstSampleAtOnceAndTheBestAtTheEnd', () => {
    sync.start();
    pong(1, 120, 500);
    expect(offsets).toEqual([500]);

    advance(SAMPLE_SPACING_MS - 120);
    pong(2, 10, 300); // the most accurate one
    advance(SAMPLE_SPACING_MS - 10);
    for (const pingId of [3, 4, 5]) {
      pong(pingId, 60, 450);
      advance(SAMPLE_SPACING_MS - 60);
    }

    expect(offsets.at(-1)).toBe(300);
  });

  it('laterRounds_reportOnlyTheirBestSample', () => {
    sync.start();
    for (const pingId of [1, 2, 3, 4, 5]) {
      pong(pingId, 10, 100);
      advance(SAMPLE_SPACING_MS - 10);
    }
    offsets = [];

    sync.resample();
    pong(6, 200, 900);
    expect(offsets).toEqual([]);

    advance(SAMPLE_SPACING_MS * 4 + MAX_RTT_MS);
    expect(offsets).toEqual([900]);
  });

  it('pongOfAnUnknownPing_isIgnored', () => {
    sync.start();
    sync.handlePong(99, now);

    expect(offsets).toEqual([]);
  });

  it('roundWithoutUsableSamples_keepsThePreviousOffset', () => {
    sync.start();
    advance(SAMPLE_SPACING_MS * 4 + MAX_RTT_MS);

    expect(offsets).toEqual([]);
  });

  it('newRound_startsEveryFiveMinutes', () => {
    sync.start();
    advance(RESAMPLE_EVERY_MS);

    expect(pings).toContain(6);
  });

  it('stop_sendsNoMorePings', () => {
    sync.start();
    sync.stop();
    advance(RESAMPLE_EVERY_MS);

    expect(pings).toEqual([1]);
  });
});
