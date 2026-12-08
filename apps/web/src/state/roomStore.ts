import type { ErrorCode } from '@pomobros/protocol';
import { createStore, type StoreApi } from 'zustand/vanilla';
import {
  foundGap,
  initialRoomState,
  roomReducer,
  type RoomAction,
  type RoomState,
} from './roomReducer.ts';

export type ConnectionStatus = 'connecting' | 'connected' | 'disconnected' | 'failed';

export interface Rejection {
  /** Increases with every rejection, so the same code twice is shown again. */
  id: number;
  commandId: string | null;
  code: ErrorCode;
}

export interface RoomStoreState {
  room: RoomState;
  connection: ConnectionStatus;
  /** Why the server refused the connection (a STOMP ERROR frame); set with connection 'failed'. */
  failure: ErrorCode | null;
  rejection: Rejection | null;
  clockOffsetMs: number;

  /** Applies a message or action with roomReducer; returns true if it found a version gap. */
  dispatch: (action: RoomAction) => boolean;
  setConnection: (status: ConnectionStatus) => void;
  fail: (code: ErrorCode) => void;
  reject: (commandId: string | null, code: ErrorCode) => void;
  dismissRejection: () => void;
  setClockOffset: (offsetMs: number) => void;
}

export type RoomStore = StoreApi<RoomStoreState>;

/** One store per room view (ADR 0013): it wraps roomReducer; components read it with selectors. */
export function createRoomStore(roomId: string): RoomStore {
  return createStore<RoomStoreState>()((set, get) => ({
    room: initialRoomState(roomId),
    connection: 'connecting',
    failure: null,
    rejection: null,
    clockOffsetMs: 0,

    dispatch: (action) => {
      const before = get().room;
      const after = roomReducer(before, action);
      if (after !== before) set({ room: after });
      return action.type !== 'SNAPSHOT_EXPECTED' && foundGap(before, after);
    },
    setConnection: (connection) => {
      set({ connection });
    },
    fail: (failure) => {
      set({ connection: 'failed', failure });
    },
    reject: (commandId, code) => {
      set((state) => ({ rejection: { id: (state.rejection?.id ?? 0) + 1, commandId, code } }));
    },
    dismissRejection: () => {
      set({ rejection: null });
    },
    setClockOffset: (clockOffsetMs) => {
      set({ clockOffsetMs });
    },
  }));
}
