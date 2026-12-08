import type { ErrorCode } from '@pomobros/protocol';
import { useCallback, useEffect, useRef, useState } from 'react';
import {
  RoomConnection,
  type CommandName,
  type CommandPayload,
  type CreateStompClient,
} from '../../realtime/RoomConnection.ts';
import { createRoomStore, type RoomStore } from '../../state/roomStore.ts';

export interface UseRoomConnectionOptions {
  roomId: string;
  token: string;
  onCredentialsRejected: (code: ErrorCode) => void;
  createClient?: CreateStompClient | undefined;
}

/** The room's store and its STOMP session for as long as the component is mounted. */
export function useRoomConnection({
  roomId,
  token,
  onCredentialsRejected,
  createClient,
}: UseRoomConnectionOptions) {
  const [store] = useState<RoomStore>(() => createRoomStore(roomId));
  // Fixed at mount: a new factory on a later render must not open another session.
  const [clientFactory] = useState(() => createClient);
  const connection = useRef<RoomConnection | null>(null);
  const rejected = useRef(onCredentialsRejected);
  useEffect(() => {
    rejected.current = onCredentialsRejected;
  });

  useEffect(() => {
    const current = new RoomConnection({
      roomId,
      token,
      store,
      onCredentialsRejected: (code) => {
        rejected.current(code);
      },
      ...(clientFactory === undefined ? {} : { createClient: clientFactory }),
    });
    connection.current = current;
    current.start();
    return () => {
      current.stop();
      connection.current = null;
    };
  }, [roomId, token, store, clientFactory]);

  const send = useCallback(
    <K extends CommandName>(name: K, payload: CommandPayload<K>) =>
      connection.current?.send(name, payload) ?? null,
    [],
  );

  return { store, send };
}
