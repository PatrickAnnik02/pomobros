import type { RunningTimer } from '@pomobros/protocol';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createRoomStore, type RoomStore } from '../state/roomStore.ts';
import { FakeStompClient } from '../test/fakeStompClient.ts';
import {
  atVersion,
  commandRejected,
  participantJoined,
  phaseChangedDeadline,
  ROOM_ID,
  roomSnapshot,
  timePong,
} from '../test/protocolFixtures.ts';
import { PHASE_END_GRACE_MS, RoomConnection } from './RoomConnection.ts';

const PRIVATE = '/user/queue/rooms/';
const TOPIC = '/topic/rooms/';

describe('RoomConnection (SPEC §4.3, §4.7, §5.1)', () => {
  let now: number;
  let store: RoomStore;
  let client: FakeStompClient;
  let rejected: string[];
  let connection: RoomConnection;

  beforeEach(() => {
    vi.useFakeTimers();
    now = roomSnapshot.serverTimeMs;
    store = createRoomStore(ROOM_ID);
    rejected = [];
    connection = new RoomConnection({
      roomId: ROOM_ID,
      token: 'pbt_token',
      store,
      brokerURL: 'ws://pomobros.test/ws',
      clock: { now: () => now },
      createClient: (config) => (client = new FakeStompClient(config)),
      onCredentialsRejected: (code) => rejected.push(code),
    });
    connection.start();
  });

  afterEach(() => {
    connection.stop();
    vi.useRealTimers();
  });

  const advance = (ms: number) => {
    now += ms;
    vi.advanceTimersByTime(ms);
  };

  /** Connected, past the first clock round, with the snapshot applied. */
  const joined = () => {
    client.connect();
    client.deliver(PRIVATE, roomSnapshot);
    client.published.length = 0;
  };

  it('connect_authenticatesWithTheProtocolRoomAndToken', () => {
    expect(client.active).toBe(true);
    expect(client.config).toMatchObject({
      brokerURL: 'ws://pomobros.test/ws',
      connectHeaders: {
        'x-pomobros-protocol': '1',
        'x-pomobros-room-id': ROOM_ID,
        'x-pomobros-token': 'pbt_token',
      },
      heartbeatIncoming: 10_000,
      heartbeatOutgoing: 10_000,
    });
    expect(store.getState().connection).toBe('connecting');
  });

  it('connected_subscribesToThePrivateQueueBeforeTheTopic', () => {
    client.connect();

    expect(client.subscriptions.map((s) => s.destination)).toEqual([
      `/user/queue/rooms/${ROOM_ID}`,
      `/topic/rooms/${ROOM_ID}`,
    ]);
    expect(store.getState().connection).toBe('connected');
  });

  it('snapshotAndEvents_buildTheRoomState', () => {
    joined();
    client.deliver(TOPIC, phaseChangedDeadline);

    expect(store.getState().room.version).toBe(58);
    expect(store.getState().room.room?.modeState.timer).toEqual(phaseChangedDeadline.payload.timer);
  });

  it('versionGap_asksForASnapshotOnce', () => {
    joined();
    client.deliver(TOPIC, participantJoined); // 59 after 57
    client.deliver(TOPIC, atVersion(participantJoined, 60));

    expect(client.commandsTo('state.sync')).toHaveLength(1);
    expect(client.commandsTo('state.sync')[0]?.destination).toBe(
      `/app/rooms/${ROOM_ID}/state.sync`,
    );
  });

  it('reconnection_ignoresEventsUntilTheNewSnapshot', () => {
    joined();
    client.close();
    expect(store.getState().connection).toBe('disconnected');

    client.connect();
    client.deliver(TOPIC, atVersion(phaseChangedDeadline, 70));
    expect(client.commandsTo('state.sync')).toEqual([]);

    client.deliver(PRIVATE, atVersion(roomSnapshot, 70));
    expect(store.getState().room).toMatchObject({ version: 70, awaitingSnapshot: false });
  });

  it('commands_carryAFreshCommandIdAndTheirPayload', () => {
    joined();
    const first = connection.send('timer.skip', { expectedPhaseSeq: 12 });
    const second = connection.send('timer.pause', {});

    expect(first).not.toBe(second);
    expect(client.published).toEqual([
      {
        destination: `/app/rooms/${ROOM_ID}/timer.skip`,
        commandId: first,
        payload: { expectedPhaseSeq: 12 },
      },
      { destination: `/app/rooms/${ROOM_ID}/timer.pause`, commandId: second, payload: {} },
    ]);
  });

  it('commandsWhileDisconnected_areNotQueued', () => {
    joined();
    client.close();

    expect(connection.send('timer.pause', {})).toBeNull();
    client.connect();
    expect(client.commandsTo('timer.pause')).toEqual([]);
  });

  it('rejection_reachesTheStore', () => {
    joined();
    client.deliver(PRIVATE, commandRejected);

    expect(store.getState().rejection).toMatchObject({
      commandId: commandRejected.payload.commandId,
      code: 'NOT_ALLOWED_IN_STRICT_FOCUS',
    });
  });

  it('pong_setsTheClockOffset', () => {
    client.connect();
    const ping = client.commandsTo('time.ping')[0];
    const pingId = (ping?.payload as { pingId: number }).pingId;
    advance(40);
    // The server answered 20 ms after the ping was sent, by a clock 1500 ms ahead.
    client.deliver(PRIVATE, {
      ...timePong,
      payload: { pingId, serverTimeMs: now - 20 + 1500 },
    });

    expect(store.getState().clockOffsetMs).toBe(1500);
  });

  it('rejectedToken_stopsRetryingAndForgetsTheIdentity', () => {
    client.connect();
    client.error('INVALID_TOKEN');

    expect(store.getState()).toMatchObject({ connection: 'failed', failure: 'INVALID_TOKEN' });
    expect(client.active).toBe(false);
    expect(rejected).toEqual(['INVALID_TOKEN']);
  });

  it('otherConnectionError_keepsTheIdentity', () => {
    client.error('UNSUPPORTED_PROTOCOL_VERSION');

    expect(store.getState().failure).toBe('UNSUPPORTED_PROTOCOL_VERSION');
    expect(rejected).toEqual([]);
  });

  it('unknownErrorHeader_isAnInternalError', () => {
    client.error('SOMETHING_NEW');

    expect(store.getState().failure).toBe('INTERNAL_ERROR');
  });

  it('phaseStillOnScreen3sAfterItsEnd_asksForASnapshotOnce', () => {
    joined();
    const timer = roomSnapshot.payload.modeState.timer as RunningTimer;
    const untilEnd = timer.endsAtMs - now;

    advance(untilEnd + PHASE_END_GRACE_MS - 1);
    expect(client.commandsTo('state.sync')).toEqual([]);

    advance(1);
    expect(client.commandsTo('state.sync')).toHaveLength(1);

    // The snapshot still shows the same phase: no loop of syncs.
    client.deliver(PRIVATE, roomSnapshot);
    advance(PHASE_END_GRACE_MS * 2);
    expect(client.commandsTo('state.sync')).toHaveLength(1);
  });

  it('phaseChangedInTime_needsNoSnapshot', () => {
    joined();
    const timer = roomSnapshot.payload.modeState.timer as RunningTimer;
    advance(timer.endsAtMs - now);
    client.deliver(TOPIC, phaseChangedDeadline);

    advance(PHASE_END_GRACE_MS);
    expect(client.commandsTo('state.sync')).toEqual([]);
  });
});
