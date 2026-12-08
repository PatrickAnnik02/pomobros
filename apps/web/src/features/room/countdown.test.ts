import type { Settings, Timer } from '@pomobros/protocol';
import { describe, expect, it } from 'vitest';
import { roomSnapshot, timerPaused } from '../../test/protocolFixtures.ts';
import { countdownSeconds, formatCountdown } from './countdown.ts';

const settings: Settings = roomSnapshot.payload.settings;
const running = roomSnapshot.payload.modeState.timer as Extract<Timer, { status: 'RUNNING' }>;
const idle: Timer = {
  ...running,
  status: 'IDLE',
  phase: null,
  cycle: null,
  startedAtMs: null,
  endsAtMs: null,
  durationMs: null,
  remainingMs: null,
};

describe('countdownSeconds (SPEC §5.1)', () => {
  it('running_countsDownFromTheAbsoluteDeadline', () => {
    expect(countdownSeconds(running, settings, running.endsAtMs - 60_000)).toBe(60);
    expect(countdownSeconds(running, settings, running.endsAtMs - 59_001)).toBe(60);
    expect(countdownSeconds(running, settings, running.endsAtMs - 59_000)).toBe(59);
  });

  it('running_staysAtZeroUntilTheServerChangesThePhase', () => {
    expect(countdownSeconds(running, settings, running.endsAtMs + 2_500)).toBe(0);
  });

  it('paused_showsWhatWasLeft', () => {
    expect(countdownSeconds(timerPaused.payload.timer, settings, 0)).toBe(
      Math.ceil(timerPaused.payload.timer.remainingMs / 1000),
    );
  });

  it('idle_showsTheFirstPhase', () => {
    expect(countdownSeconds(idle, settings, 0)).toBe(60); // planning of 60 s
    expect(countdownSeconds(idle, { ...settings, planningMs: 0 }, 0)).toBe(1500); // 25 min focus
  });

  it('finished_showsZero', () => {
    expect(countdownSeconds({ ...idle, status: 'FINISHED' }, settings, 0)).toBe(0);
  });
});

describe('formatCountdown', () => {
  it.each([
    [0, '00:00'],
    [5, '00:05'],
    [65, '01:05'],
    [1500, '25:00'],
    [5400, '90:00'],
  ])('%i s → %s', (seconds, text) => {
    expect(formatCountdown(seconds)).toBe(text);
  });
});
