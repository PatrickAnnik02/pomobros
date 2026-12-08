import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, createRoom, joinRoom, NetworkError, previewRoom } from './http.ts';

function respond(status: number, body: unknown) {
  return vi.fn<typeof fetch>().mockImplementation(() =>
    Promise.resolve(
      new Response(JSON.stringify(body), {
        status,
        headers: { 'Content-Type': 'application/json' },
      }),
    ),
  );
}

describe('HTTP API client (SPEC §4.2)', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('createRoom_postsTheRequestAsJson', async () => {
    const access = { roomId: 'r', code: 'K7M2QX', joinUrl: 'x', participant: {} };
    const fetchMock = respond(201, access);
    vi.stubGlobal('fetch', fetchMock);

    await expect(createRoom({ nickname: 'Ana' })).resolves.toEqual(access);
    const [path, init] = fetchMock.mock.calls[0] ?? [];
    expect(path).toBe('/api/rooms');
    expect(init?.method).toBe('POST');
    expect(init?.body).toBe('{"nickname":"Ana"}');
  });

  it('codeAsPeopleTypeIt_isSentEncoded', async () => {
    const fetchMock = respond(200, {});
    vi.stubGlobal('fetch', fetchMock);

    await previewRoom('k7m 2qx');
    await joinRoom('k7m 2qx', { nickname: 'Lu' });

    expect(fetchMock.mock.calls.map(([path]) => path)).toEqual([
      '/api/rooms/k7m%202qx',
      '/api/rooms/k7m%202qx/participants',
    ]);
  });

  it('problemDetails_becomeAnApiErrorWithItsCode', async () => {
    vi.stubGlobal(
      'fetch',
      respond(409, { type: 't', title: 'Nickname taken', status: 409, code: 'NICKNAME_TAKEN' }),
    );

    const error: unknown = await joinRoom('K7M2QX', { nickname: 'Ana' }).catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).code).toBe('NICKNAME_TAKEN');
  });

  it('unreachableServer_isANetworkError', async () => {
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new TypeError('offline')));

    await expect(previewRoom('K7M2QX')).rejects.toBeInstanceOf(NetworkError);
  });

  it('errorThatIsNotTheApi_isANetworkError', async () => {
    // For example the dev proxy answering 502 while the server is down.
    vi.stubGlobal(
      'fetch',
      vi
        .fn<typeof fetch>()
        .mockResolvedValue(new Response('<html>Bad gateway</html>', { status: 502 })),
    );

    await expect(previewRoom('K7M2QX')).rejects.toBeInstanceOf(NetworkError);
  });
});
