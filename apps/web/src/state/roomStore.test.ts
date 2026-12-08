import { describe, expect, it } from 'vitest';
import {
  participantJoined,
  phaseChangedDeadline,
  ROOM_ID,
  roomSnapshot,
} from '../test/protocolFixtures.ts';
import { createRoomStore } from './roomStore.ts';

describe('roomStore', () => {
  it('dispatch_reportsAGapOnlyWhenItIsFound', () => {
    const store = createRoomStore(ROOM_ID);
    const { dispatch } = store.getState();

    expect(dispatch(roomSnapshot)).toBe(false);
    expect(dispatch(participantJoined)).toBe(true); // 59 after 57
    expect(dispatch(phaseChangedDeadline)).toBe(false); // already waiting for a snapshot
  });

  it('expectingASnapshot_isNotAGap', () => {
    const store = createRoomStore(ROOM_ID);
    store.getState().dispatch(roomSnapshot);

    expect(store.getState().dispatch({ type: 'SNAPSHOT_EXPECTED' })).toBe(false);
    expect(store.getState().room.awaitingSnapshot).toBe(true);
  });

  it('sameRejectionTwice_isShownAsANewOne', () => {
    const store = createRoomStore(ROOM_ID);
    store.getState().reject('a', 'STALE_PHASE');
    const first = store.getState().rejection;
    store.getState().reject('b', 'STALE_PHASE');

    expect(store.getState().rejection?.id).not.toBe(first?.id);
    store.getState().dismissRejection();
    expect(store.getState().rejection).toBeNull();
  });

  it('fail_marksTheConnectionFailedWithItsCode', () => {
    const store = createRoomStore(ROOM_ID);
    store.getState().fail('INVALID_TOKEN');

    expect(store.getState()).toMatchObject({ connection: 'failed', failure: 'INVALID_TOKEN' });
  });
});
