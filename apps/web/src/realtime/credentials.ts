import type { ParticipantCredentials } from '@pomobros/protocol';

// SPEC §5.4: the reconnect token lives under pomobros:room:{roomId}. On desktop it is sessionStorage,
// so a reload keeps the identity and two tabs can be two participants. The mobile variant
// (localStorage with a 12 h expiry, chosen by clientKind) arrives in phase 2.

const keyOf = (roomId: string) => `pomobros:room:${roomId}`;

function isCredentials(value: unknown): value is ParticipantCredentials {
  if (typeof value !== 'object' || value === null) return false;
  const candidate = value as Partial<ParticipantCredentials>;
  return (
    typeof candidate.participantId === 'string' && typeof candidate.reconnectToken === 'string'
  );
}

export function saveCredentials(
  roomId: string,
  credentials: ParticipantCredentials,
  storage: Storage = sessionStorage,
): void {
  const { participantId, reconnectToken } = credentials;
  storage.setItem(keyOf(roomId), JSON.stringify({ participantId, reconnectToken }));
}

/** The stored identity for the room, or null. A corrupt entry is removed. */
export function loadCredentials(
  roomId: string,
  storage: Storage = sessionStorage,
): ParticipantCredentials | null {
  const raw = storage.getItem(keyOf(roomId));
  if (raw === null) return null;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (isCredentials(parsed)) return parsed;
  } catch {
    // falls through to remove the entry
  }
  storage.removeItem(keyOf(roomId));
  return null;
}

export function clearCredentials(roomId: string, storage: Storage = sessionStorage): void {
  storage.removeItem(keyOf(roomId));
}
