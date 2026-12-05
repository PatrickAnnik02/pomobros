// Compile-time checks of the generated types (run by `tsc --noEmit`, not by Vitest): the unions
// are discriminated, so a client can switch over them exhaustively and send commands type-safely.
import type { ClientCommands, ServerMessage, Timer } from '../src/index.ts';

function assertNever(value: never): never {
  throw new Error(`unexpected value: ${JSON.stringify(value)}`);
}

export function describeMessage(message: ServerMessage): string {
  switch (message.type) {
    case 'ROOM_SNAPSHOT':
      return `${message.payload.code} with ${message.payload.participants.length} participants`;
    case 'PHASE_CHANGED':
      return `${message.payload.timer.phase} until ${message.payload.timer.endsAtMs}`;
    case 'TIMER_PAUSED':
      return `paused with ${message.payload.timer.remainingMs} ms left`;
    case 'TIMER_RESUMED':
      return `resumed until ${message.payload.timer.endsAtMs}`;
    case 'TIMER_STOPPED':
    case 'TIMER_RESET':
      return `idle at phaseSeq ${message.payload.timer.phaseSeq}`;
    case 'TIMER_FINISHED':
      return 'finished';
    case 'PARTICIPANT_JOINED':
      return message.payload.participant.nickname;
    case 'COMMAND_REJECTED':
      return message.payload.code;
    case 'TIME_PONG':
      return String(message.payload.serverTimeMs);
    default:
      return assertNever(message);
  }
}

export function remainingMs(timer: Timer, now: number): number | null {
  switch (timer.status) {
    case 'RUNNING':
      return timer.endsAtMs - now;
    case 'PAUSED':
      return timer.remainingMs;
    case 'IDLE':
    case 'FINISHED':
      return null;
    default:
      return assertNever(timer);
  }
}

export function destination<K extends keyof ClientCommands>(roomId: string, command: K): string {
  return `/app/rooms/${roomId}/${command}`;
}

export const skip: ClientCommands['timer.skip'] = {
  commandId: '0b9e5f2a-6c1d-4e8b-a3f7-9d2c1b0e4f68',
  payload: { expectedPhaseSeq: 12 },
};

// @ts-expect-error timer.skip needs expectedPhaseSeq
export const skipWithoutSeq: ClientCommands['timer.skip'] = { commandId: skip.commandId, payload: {} };
