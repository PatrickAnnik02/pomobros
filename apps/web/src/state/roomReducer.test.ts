import { describe, expect, it } from 'vitest';
import {
  atVersion,
  participantJoined,
  phaseChangedDeadline,
  ROOM_ID,
  roomSnapshot,
  timerFinished,
  timerPaused,
  timerReset,
  timerResumed,
  timerStopped,
} from '../test/protocolFixtures.ts';
import {
  foundGap,
  initialRoomState,
  roomReducer,
  type RoomAction,
  type RoomState,
} from './roomReducer.ts';

const reduce = (actions: RoomAction[], state: RoomState = initialRoomState(ROOM_ID)) =>
  actions.reduce(roomReducer, state);

const afterSnapshot = () => reduce([roomSnapshot]);

describe('roomReducer (SPEC §4.7)', () => {
  it('eventsBeforeTheFirstSnapshot_areDropped', () => {
    const state = reduce([phaseChangedDeadline]);

    expect(state).toEqual(initialRoomState(ROOM_ID));
  });

  it('snapshot_replacesTheWholeState', () => {
    const state = afterSnapshot();

    expect(state.version).toBe(57);
    expect(state.room).toEqual(roomSnapshot.payload);
    expect(state.awaitingSnapshot).toBe(false);
  });

  it('nextVersion_isApplied', () => {
    const state = reduce([phaseChangedDeadline], afterSnapshot());

    expect(state.version).toBe(58);
    expect(state.room?.modeState.timer).toEqual(phaseChangedDeadline.payload.timer);
  });

  it('versionAlreadyKnown_isDropped', () => {
    // An event published while the subscription was being registered is already in the snapshot.
    const stale = atVersion(phaseChangedDeadline, 57);
    const state = afterSnapshot();

    expect(roomReducer(state, stale)).toBe(state);
  });

  it('duplicateEvent_isAppliedOnce', () => {
    const state = reduce(
      [phaseChangedDeadline, participantJoined, participantJoined],
      afterSnapshot(),
    );

    expect(state.version).toBe(59);
    expect(state.room?.participants.map((p) => p.nickname)).toEqual(['Ana', 'Tomi', 'Lu']);
  });

  it('versionGap_waitsForASnapshotAndIgnoresEventsMeanwhile', () => {
    const before = afterSnapshot();
    const gap = roomReducer(before, participantJoined); // 59 after 57

    expect(foundGap(before, gap)).toBe(true);
    expect(gap.version).toBe(57);
    expect(gap.room).toEqual(roomSnapshot.payload);

    const meanwhile = roomReducer(gap, atVersion(timerPaused, 60));
    expect(meanwhile).toBe(gap);
    expect(foundGap(gap, meanwhile)).toBe(false);

    const resynced = reduce([atVersion(roomSnapshot, 60), atVersion(timerResumed, 61)], meanwhile);
    expect(resynced.awaitingSnapshot).toBe(false);
    expect(resynced.version).toBe(61);
    expect(resynced.room?.modeState.timer).toEqual(timerResumed.payload.timer);
  });

  it('newConnection_ignoresEventsUntilItsSnapshot', () => {
    const expecting = roomReducer(afterSnapshot(), { type: 'SNAPSHOT_EXPECTED' });

    expect(expecting.awaitingSnapshot).toBe(true);
    expect(roomReducer(expecting, phaseChangedDeadline)).toBe(expecting);
    expect(roomReducer(expecting, roomSnapshot).awaitingSnapshot).toBe(false);
  });

  it('messageOfAnotherRoom_isIgnored', () => {
    const state = afterSnapshot();

    expect(roomReducer(state, { ...phaseChangedDeadline, roomId: crypto.randomUUID() })).toBe(
      state,
    );
  });

  it.each([
    ['TIMER_PAUSED', timerPaused],
    ['TIMER_RESUMED', timerResumed],
    ['TIMER_STOPPED', timerStopped],
    ['TIMER_FINISHED', timerFinished],
    ['TIMER_RESET', timerReset],
  ])('%s_replacesTheTimer', (_type, event) => {
    const state = reduce([atVersion(event, 58)], afterSnapshot());

    expect(state.version).toBe(58);
    expect(state.room?.modeState.timer).toEqual(event.payload.timer);
    expect(state.room?.participants).toEqual(roomSnapshot.payload.participants);
  });

  it('snapshotWithALowerVersion_stillReplacesTheState', () => {
    // After a reconnection the server's state is the truth, whatever the client knew.
    const state = reduce(
      [atVersion(roomSnapshot, 3)],
      reduce([phaseChangedDeadline], afterSnapshot()),
    );

    expect(state.version).toBe(3);
    expect(state.room).toEqual(roomSnapshot.payload);
  });
});
