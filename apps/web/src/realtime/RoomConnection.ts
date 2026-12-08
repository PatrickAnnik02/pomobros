import type { ClientCommands, ErrorCode, ServerMessage } from '@pomobros/protocol';
import { Client, type IFrame, type IMessage } from '@stomp/stompjs';
import { isErrorCode } from '../shared/api/errorCodes.ts';
import type { RoomStore } from '../state/roomStore.ts';
import { browserClock, estimatedServerNow, type MonotonicClock } from './clock.ts';
import { ClockSync } from './clockSync.ts';

export type CommandName = keyof ClientCommands;
export type CommandPayload<K extends CommandName> = ClientCommands[K]['payload'];

/** The part of the stompjs Client the connection uses; tests pass a fake. */
export type StompClient = Pick<Client, 'activate' | 'deactivate' | 'publish' | 'subscribe'>;

/** The stompjs settings the connection uses. */
export interface StompClientConfig {
  brokerURL: string;
  connectHeaders: Record<string, string>;
  heartbeatIncoming: number;
  heartbeatOutgoing: number;
  reconnectDelay: number;
  onConnect: () => void;
  onStompError: (frame: IFrame) => void;
  onWebSocketClose: () => void;
}

export type CreateStompClient = (config: StompClientConfig) => StompClient;

// stompjs declares its settings as classes (StompConfig, StompHeaders) that are only bags of
// optional fields; assigning them onto a fresh Client is what its constructor does anyway.
const createStompClient: CreateStompClient = (config) => Object.assign(new Client(), config);

export const PROTOCOL_VERSION = '1';
export const HEARTBEAT_MS = 10_000;
/** Phase 1 retries at a fixed interval; backoff with jitter arrives in phase 2 (SPEC §5.4). */
export const RECONNECT_DELAY_MS = 2_000;
/** At 00:00 the client waits for PHASE_CHANGED; after this long without it, it asks for a snapshot (SPEC §5.1). */
export const PHASE_END_GRACE_MS = 3_000;

/** Codes after which the stored identity is useless: it is removed and nothing is retried (SPEC §5.4). */
const CREDENTIALS_REJECTED: ReadonlySet<ErrorCode> = new Set([
  'INVALID_TOKEN',
  'KICKED',
  'ROOM_NOT_FOUND',
]);

export interface RoomConnectionOptions {
  roomId: string;
  token: string;
  store: RoomStore;
  /** Called when the server rejects the stored identity, to forget it. */
  onCredentialsRejected?: (code: ErrorCode) => void;
  createClient?: CreateStompClient;
  brokerURL?: string;
  clock?: MonotonicClock;
  /** Where visibilitychange is observed; the document by default. */
  visibility?: Pick<Document, 'visibilityState' | 'addEventListener' | 'removeEventListener'>;
}

/** The WebSocket endpoint on the page's own origin (ADR 0015); in development Vite proxies it. */
export function defaultBrokerURL(location: Location = window.location): string {
  return `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`;
}

/**
 * The STOMP session of one participant in one room (SPEC §4.3, §4.7, §5.1): authenticates in the
 * CONNECT, subscribes to the private queue and then to the room topic, feeds every message to the
 * store, keeps the clock offset and sends commands.
 */
export class RoomConnection {
  private readonly options: RoomConnectionOptions;
  private readonly client: StompClient;
  private readonly clock: MonotonicClock;
  private readonly clockSync: ClockSync;
  private readonly visibility: NonNullable<RoomConnectionOptions['visibility']>;
  private connected = false;
  private stopped = false;
  private unsubscribeStore: (() => void) | undefined;
  private phaseEndTimer: ReturnType<typeof setTimeout> | undefined;
  /** phaseSeq for which the phase-end watchdog already asked for a snapshot. */
  private syncedForPhaseSeq: number | undefined;

  constructor(options: RoomConnectionOptions) {
    this.options = options;
    this.clock = options.clock ?? browserClock;
    this.visibility = options.visibility ?? document;
    this.clockSync = new ClockSync({
      clock: this.clock,
      sendPing: (pingId) => {
        this.send('time.ping', { pingId });
      },
      onOffset: (offsetMs) => {
        options.store.getState().setClockOffset(offsetMs);
      },
    });
    const createClient = options.createClient ?? createStompClient;
    this.client = createClient({
      brokerURL: options.brokerURL ?? defaultBrokerURL(),
      connectHeaders: {
        'x-pomobros-protocol': PROTOCOL_VERSION,
        'x-pomobros-room-id': options.roomId,
        'x-pomobros-token': options.token,
      },
      heartbeatIncoming: HEARTBEAT_MS,
      heartbeatOutgoing: HEARTBEAT_MS,
      reconnectDelay: RECONNECT_DELAY_MS,
      onConnect: () => {
        this.handleConnect();
      },
      onStompError: (frame) => {
        this.handleStompError(frame);
      },
      onWebSocketClose: () => {
        this.handleClose();
      },
    });
  }

  start(): void {
    this.stopped = false;
    this.options.store.getState().setConnection('connecting');
    this.unsubscribeStore = this.options.store.subscribe((state, previous) => {
      if (state.room.room?.modeState.timer !== previous.room.room?.modeState.timer) {
        this.watchPhaseEnd();
      }
    });
    this.visibility.addEventListener('visibilitychange', this.handleVisibility);
    this.client.activate();
  }

  stop(): void {
    this.stopped = true;
    this.connected = false;
    this.clockSync.stop();
    clearTimeout(this.phaseEndTimer);
    this.unsubscribeStore?.();
    this.visibility.removeEventListener('visibilitychange', this.handleVisibility);
    void this.client.deactivate();
  }

  /**
   * Sends a command with a fresh commandId and returns it, or null while disconnected: commands are
   * not queued, and the controls are disabled meanwhile (SPEC §5.4).
   */
  send<K extends CommandName>(name: K, payload: CommandPayload<K>): string | null {
    if (!this.connected) return null;
    const commandId = crypto.randomUUID();
    this.client.publish({
      destination: `/app/rooms/${this.options.roomId}/${name}`,
      body: JSON.stringify({ commandId, payload }),
    });
    return commandId;
  }

  private handleConnect(): void {
    const { roomId, store } = this.options;
    this.connected = true;
    // Whatever arrives before the snapshot of this session is already in it (SPEC §4.3).
    store.getState().dispatch({ type: 'SNAPSHOT_EXPECTED' });
    store.getState().setConnection('connected');
    // The private queue first: the snapshot comes through it when the topic subscription is processed.
    this.client.subscribe(`/user/queue/rooms/${roomId}`, this.handleMessage);
    this.client.subscribe(`/topic/rooms/${roomId}`, this.handleMessage);
    this.clockSync.start();
  }

  private readonly handleMessage = (frame: IMessage): void => {
    let message: ServerMessage;
    try {
      message = JSON.parse(frame.body) as ServerMessage;
    } catch {
      return; // the server only sends messages of the contract; nothing to apply
    }
    const state = this.options.store.getState();
    switch (message.type) {
      case 'TIME_PONG':
        this.clockSync.handlePong(message.payload.pingId, message.payload.serverTimeMs);
        return;
      case 'COMMAND_REJECTED':
        state.reject(message.payload.commandId, message.payload.code);
        return;
      default:
        if (state.dispatch(message)) this.send('state.sync', {});
    }
  };

  private handleStompError(frame: IFrame): void {
    // The server closes the session after an ERROR frame (SPEC §4.3); retrying would get the same.
    const header = frame.headers.message;
    const code = isErrorCode(header) ? header : 'INTERNAL_ERROR';
    this.stop();
    this.options.store.getState().fail(code);
    if (CREDENTIALS_REJECTED.has(code)) this.options.onCredentialsRejected?.(code);
  }

  private handleClose(): void {
    this.connected = false;
    this.clockSync.stop();
    if (this.stopped) return;
    this.options.store.getState().setConnection('disconnected');
  }

  private readonly handleVisibility = (): void => {
    if (this.connected && this.visibility.visibilityState === 'visible') this.clockSync.resample();
  };

  /** Asks for a snapshot if a running phase is still on screen 3 s after its end (SPEC §5.1). */
  private watchPhaseEnd(): void {
    clearTimeout(this.phaseEndTimer);
    const { room, clockOffsetMs } = this.options.store.getState();
    const timer = room.room?.modeState.timer;
    if (timer?.status !== 'RUNNING' || this.syncedForPhaseSeq === timer.phaseSeq) return;
    const delay =
      timer.endsAtMs + PHASE_END_GRACE_MS - estimatedServerNow(this.clock, clockOffsetMs);
    this.phaseEndTimer = setTimeout(
      () => {
        this.syncedForPhaseSeq = timer.phaseSeq;
        this.send('state.sync', {});
      },
      Math.max(0, delay),
    );
  }
}
