import type {
  CreateRoomRequest,
  ErrorCode,
  JoinRoomRequest,
  Problem,
  RoomAccess,
  RoomPreview,
} from '@pomobros/protocol';
import { isErrorCode } from './errorCodes.ts';

/** The server answered with a Problem Details body (SPEC §4.2); the UI translates its `code`. */
export class ApiError extends Error {
  readonly problem: Problem;

  constructor(problem: Problem) {
    super(`${String(problem.status)} ${problem.code}: ${problem.title}`);
    this.name = 'ApiError';
    this.problem = problem;
  }

  get code(): ErrorCode {
    return this.problem.code;
  }
}

/** The server could not be reached, or answered something that is not the API (a proxy error page). */
export class NetworkError extends Error {
  constructor(options?: ErrorOptions) {
    super('The server could not be reached', options);
    this.name = 'NetworkError';
  }
}

function isProblem(body: unknown): body is Problem {
  if (typeof body !== 'object' || body === null) return false;
  const candidate = body as Partial<Problem>;
  return typeof candidate.status === 'number' && isErrorCode(candidate.code);
}

async function request<T>(method: 'GET' | 'POST', path: string, body?: unknown): Promise<T> {
  const init: RequestInit = {
    method,
    headers:
      body === undefined
        ? { Accept: 'application/json' }
        : { Accept: 'application/json', 'Content-Type': 'application/json' },
  };
  if (body !== undefined) init.body = JSON.stringify(body);

  let response: Response;
  try {
    response = await fetch(path, init);
  } catch (cause) {
    throw new NetworkError({ cause });
  }

  let payload: unknown;
  try {
    payload = await response.json();
  } catch (cause) {
    throw new NetworkError({ cause });
  }
  if (response.ok) return payload as T;
  if (isProblem(payload)) throw new ApiError(payload);
  throw new NetworkError();
}

const roomPath = (code: string) => `/api/rooms/${encodeURIComponent(code)}`;

/** POST /api/rooms: creates a room and joins it as host. */
export function createRoom(body: CreateRoomRequest): Promise<RoomAccess> {
  return request('POST', '/api/rooms', body);
}

/** GET /api/rooms/{code}: what the lobby shows before asking for a nickname. The code may be typed loosely. */
export function previewRoom(code: string): Promise<RoomPreview> {
  return request('GET', roomPath(code));
}

/** POST /api/rooms/{code}/participants: joins with a new identity. */
export function joinRoom(code: string, body: JoinRoomRequest): Promise<RoomAccess> {
  return request('POST', `${roomPath(code)}/participants`, body);
}
