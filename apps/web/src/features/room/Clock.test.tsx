import type { PausedTimer, RunningTimer, Settings, Timer } from '@pomobros/protocol';
import { act, render, screen } from '@testing-library/react';
import { axe } from 'jest-axe';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { roomSnapshot, timerPaused } from '../../test/protocolFixtures.ts';
import { Clock } from './Clock.tsx';

const settings: Settings = roomSnapshot.payload.settings; // planning 60 s, no target
const running = roomSnapshot.payload.modeState.timer as RunningTimer; // PLANNING, cycle 4

describe('Clock', () => {
  let now: number;
  const clock = { now: () => now };

  beforeEach(() => {
    vi.useFakeTimers();
    now = running.endsAtMs - 5_000;
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  const advance = (ms: number) => {
    act(() => {
      now += ms;
      vi.advanceTimersByTime(ms);
    });
  };

  it('running_countsDownFromTheDeadline', () => {
    render(<Clock timer={running} settings={settings} clockOffsetMs={0} clock={clock} />);
    expect(screen.getByText('00:05')).toBeInTheDocument();

    advance(1_000);
    expect(screen.getByText('00:04')).toBeInTheDocument();
  });

  it('offset_isAppliedToTheLocalClock', () => {
    // The server is 2 s ahead of this client: 3 s are left, not 5.
    render(<Clock timer={running} settings={settings} clockOffsetMs={2_000} clock={clock} />);

    expect(screen.getByText('00:03')).toBeInTheDocument();
  });

  it('atZero_waitsForTheServerInsteadOfAdvancing', () => {
    render(<Clock timer={running} settings={settings} clockOffsetMs={0} clock={clock} />);
    advance(10_000);

    expect(screen.getByText('00:00')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Planificación');
  });

  it('keepsCountingWhileTheTabIsHidden', () => {
    render(<Clock timer={running} settings={settings} clockOffsetMs={0} clock={clock} />);
    vi.spyOn(document, 'hidden', 'get').mockReturnValue(true);
    act(() => {
      document.dispatchEvent(new Event('visibilitychange'));
    });

    advance(2_000);
    expect(screen.getByText('00:03')).toBeInTheDocument();
  });

  it('showsThePhaseAndTheCycle', () => {
    render(
      <Clock
        timer={running}
        settings={{ ...settings, targetCycles: 6 }}
        clockOffsetMs={0}
        clock={clock}
      />,
    );

    expect(screen.getByRole('status')).toHaveTextContent('Planificación');
    expect(screen.getByText('Ciclo 4 de 6')).toBeInTheDocument();
  });

  it('paused_showsWhatWasLeft', () => {
    const paused: PausedTimer = { ...timerPaused.payload.timer, remainingMs: 61_000 };
    render(<Clock timer={paused} settings={settings} clockOffsetMs={0} clock={clock} />);

    expect(screen.getByText('01:01')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Recreo corto · en pausa');
  });

  it('idle_showsTheFirstPhaseAndTheTarget', () => {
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
    render(
      <Clock
        timer={idle}
        settings={{ ...settings, planningMs: 0, targetCycles: 4 }}
        clockOffsetMs={0}
        clock={clock}
      />,
    );

    expect(screen.getByText('25:00')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Listo para empezar');
    expect(screen.getByText('Meta: 4 ciclos')).toBeInTheDocument();
  });

  it('hasNoDetectableAccessibilityViolations', async () => {
    vi.useRealTimers();
    const { container } = render(
      <Clock timer={running} settings={settings} clockOffsetMs={0} clock={clock} />,
    );

    expect(await axe(container)).toHaveNoViolations();
  });
});
