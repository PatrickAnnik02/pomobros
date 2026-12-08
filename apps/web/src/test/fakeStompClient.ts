import type { IFrame, IMessage } from '@stomp/stompjs';
import type { StompClientConfig, StompClient } from '../realtime/RoomConnection.ts';

export interface PublishedCommand {
  destination: string;
  commandId: string;
  payload: unknown;
}

/** A stompjs client without a socket: the test plays the server through its callbacks. */
export class FakeStompClient implements StompClient {
  readonly config: StompClientConfig;
  readonly subscriptions: { destination: string; callback: (message: IMessage) => void }[] = [];
  readonly published: PublishedCommand[] = [];
  active = false;

  constructor(config: StompClientConfig) {
    this.config = config;
  }

  activate(): void {
    this.active = true;
  }

  deactivate(): Promise<void> {
    this.active = false;
    return Promise.resolve();
  }

  publish({ destination, body }: { destination: string; body?: string }): void {
    const { commandId, payload } = JSON.parse(body ?? '{}') as {
      commandId: string;
      payload: unknown;
    };
    this.published.push({ destination, commandId, payload });
  }

  subscribe(destination: string, callback: (message: IMessage) => void) {
    this.subscriptions.push({ destination, callback });
    return { id: String(this.subscriptions.length), unsubscribe: () => undefined };
  }

  // The server's side.

  connect(): void {
    this.subscriptions.length = 0;
    this.config.onConnect();
  }

  /** Delivers a message on the subscription whose destination starts with the prefix. */
  deliver(prefix: '/user/queue/rooms/' | '/topic/rooms/', message: unknown): void {
    const subscription = this.subscriptions.find((s) => s.destination.startsWith(prefix));
    if (subscription === undefined) throw new Error(`no subscription to ${prefix}`);
    subscription.callback({ body: JSON.stringify(message) } as IMessage);
  }

  error(code: string): void {
    this.config.onStompError({ headers: { message: code }, body: 'detail' } as unknown as IFrame);
  }

  close(): void {
    this.config.onWebSocketClose();
  }

  commandsTo(name: string): PublishedCommand[] {
    return this.published.filter((c) => c.destination.endsWith(`/${name}`));
  }
}
