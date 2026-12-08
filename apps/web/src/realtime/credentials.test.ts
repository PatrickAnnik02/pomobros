import { describe, expect, it } from 'vitest';
import { clearCredentials, loadCredentials, saveCredentials } from './credentials.ts';

const credentials = { participantId: 'p-1', reconnectToken: 'pbt_secret' };

describe('stored identity (SPEC §5.4)', () => {
  it('isKeptPerRoomInSessionStorage', () => {
    saveCredentials('room-a', credentials);

    expect(sessionStorage.getItem('pomobros:room:room-a')).not.toBeNull();
    expect(loadCredentials('room-a')).toEqual(credentials);
    expect(loadCredentials('room-b')).toBeNull();
  });

  it('clear_forgetsIt', () => {
    saveCredentials('room-a', credentials);
    clearCredentials('room-a');

    expect(loadCredentials('room-a')).toBeNull();
  });

  it('corruptEntry_isRemoved', () => {
    sessionStorage.setItem('pomobros:room:room-a', '{"participantId":1}');

    expect(loadCredentials('room-a')).toBeNull();
    expect(sessionStorage.getItem('pomobros:room:room-a')).toBeNull();
  });

  it('keepsOnlyTheIdentity', () => {
    saveCredentials('room-a', { ...credentials, extra: 'x' } as typeof credentials);

    expect(JSON.parse(sessionStorage.getItem('pomobros:room:room-a') ?? '')).toEqual(credentials);
  });
});
