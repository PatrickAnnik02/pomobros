import type { RunningTimer, Timer } from '@pomobros/protocol';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import {
  phaseChangedDeadline,
  roomSnapshot,
  timerFinished,
  timerPaused,
  timerStopped,
} from '../../test/protocolFixtures.ts';
import { HostControls, type SendCommand } from './HostControls.tsx';

const planning = roomSnapshot.payload.modeState.timer as RunningTimer; // phaseSeq 12
const focus = phaseChangedDeadline.payload.timer;

function renderControls(timer: Timer, { strict = false, isHost = true, connected = true } = {}) {
  const send = vi.fn<SendCommand>();
  render(
    <HostControls
      timer={timer}
      strict={strict}
      isHost={isHost}
      connected={connected}
      send={send}
    />,
  );
  return send;
}

const buttonNames = () => screen.queryAllByRole('button').map((b) => b.textContent);

describe('HostControls (SPEC §3.3)', () => {
  it('member_seesWhoControlsTheClock', () => {
    renderControls(planning, { isHost: false });

    expect(screen.queryAllByRole('button')).toEqual([]);
    expect(screen.getByText('Solo el anfitrión controla el reloj.')).toBeInTheDocument();
  });

  it.each([
    ['IDLE', timerStopped.payload.timer, ['Empezar']],
    ['RUNNING', planning, ['Pausar', 'Saltar fase', 'Detener']],
    ['PAUSED', timerPaused.payload.timer, ['Reanudar', 'Detener']],
    ['FINISHED', timerFinished.payload.timer, ['Reiniciar']],
  ])('%s_offersItsTransitions', (_status, timer, names) => {
    renderControls(timer);

    expect(buttonNames()).toEqual(names);
  });

  it('skip_sendsThePhaseItMeansToSkip', async () => {
    const send = renderControls(planning);

    await userEvent.click(screen.getByRole('button', { name: 'Saltar fase' }));

    expect(send).toHaveBeenCalledWith('timer.skip', { expectedPhaseSeq: 12 });
  });

  it.each([
    ['Empezar', timerStopped.payload.timer, 'timer.start'],
    ['Pausar', planning, 'timer.pause'],
    ['Detener', planning, 'timer.stop'],
    ['Reanudar', timerPaused.payload.timer, 'timer.resume'],
    ['Reiniciar', timerFinished.payload.timer, 'timer.reset'],
  ])('%s_sendsItsCommand', async (name, timer, command) => {
    const send = renderControls(timer);

    await userEvent.click(screen.getByRole('button', { name }));

    expect(send).toHaveBeenCalledWith(command, {});
  });

  it('strictFocus_cannotBePausedNorSkipped', () => {
    renderControls(focus, { strict: true });

    expect(screen.getByRole('button', { name: 'Pausar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Saltar fase' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Detener' })).toBeEnabled();
    expect(screen.getByText(/no se puede pausar ni saltar/)).toBeInTheDocument();
  });

  it('strictPlanning_canBePausedAndSkipped', () => {
    renderControls(planning, { strict: true });

    expect(screen.getByRole('button', { name: 'Pausar' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Saltar fase' })).toBeEnabled();
  });

  it('disconnected_disablesEveryControl', () => {
    renderControls(planning, { connected: false });

    for (const button of screen.getAllByRole('button')) expect(button).toBeDisabled();
  });
});
