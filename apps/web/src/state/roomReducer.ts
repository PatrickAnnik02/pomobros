import type {
  CommandRejectedMessage,
  RoomSnapshotMessage,
  RoomSnapshotPayload,
  ServerMessage,
  TimePongMessage,
} from '@pomobros/protocol';

// The room state in the client (SPEC §4.7, ADR 0013): a pure function of the snapshot and the
// versioned events that follow it, the same for live messages and for test fixtures.

/** A message that changes the room: the snapshot or a room event. Private replies are not here. */
export type RoomMessage = Exclude<ServerMessage, CommandRejectedMessage | TimePongMessage>;
export type RoomEvent = Exclude<RoomMessage, RoomSnapshotMessage>;

/** A new connection: whatever arrives before its snapshot is already in it. */
export interface SnapshotExpected {
  type: 'SNAPSHOT_EXPECTED';
}

export type RoomAction = RoomMessage | SnapshotExpected;

export interface RoomState {
  roomId: string;
  /** knownVersion: the version of the last snapshot or event applied. */
  version: number;
  /** null until the first snapshot. */
  room: RoomSnapshotPayload | null;
  /** Events are ignored until the next snapshot: before the first one, after a gap or a reconnection. */
  awaitingSnapshot: boolean;
}

export function initialRoomState(roomId: string): RoomState {
  return { roomId, version: 0, room: null, awaitingSnapshot: true };
}

/** Whether going from `before` to `after` found a version gap, so the client must send state.sync. */
export function foundGap(before: RoomState, after: RoomState): boolean {
  return !before.awaitingSnapshot && after.awaitingSnapshot;
}

export function roomReducer(state: RoomState, action: RoomAction): RoomState {
  if (action.type === 'SNAPSHOT_EXPECTED') {
    return state.awaitingSnapshot ? state : { ...state, awaitingSnapshot: true };
  }
  if (action.roomId !== state.roomId) return state;
  if (action.type === 'ROOM_SNAPSHOT') {
    // A snapshot replaces the whole state; nothing is merged.
    return { ...state, version: action.version, room: action.payload, awaitingSnapshot: false };
  }
  if (state.awaitingSnapshot || state.room === null) return state;
  if (action.version <= state.version) return state; // duplicate, or already in the snapshot
  if (action.version > state.version + 1) return { ...state, awaitingSnapshot: true };
  return { ...state, version: action.version, room: applyEvent(state.room, action) };
}

function applyEvent(room: RoomSnapshotPayload, event: RoomEvent): RoomSnapshotPayload {
  switch (event.type) {
    case 'PHASE_CHANGED':
    case 'TIMER_PAUSED':
    case 'TIMER_RESUMED':
    case 'TIMER_STOPPED':
    case 'TIMER_FINISHED':
    case 'TIMER_RESET':
      return { ...room, modeState: { ...room.modeState, timer: event.payload.timer } };
    case 'PARTICIPANT_JOINED': {
      const { participant } = event.payload;
      // A join is always a new identity; seeing it twice changes nothing.
      if (room.participants.some((p) => p.participantId === participant.participantId)) return room;
      return { ...room, participants: [...room.participants, participant] };
    }
    default: {
      const unhandled: never = event;
      return unhandled;
    }
  }
}
