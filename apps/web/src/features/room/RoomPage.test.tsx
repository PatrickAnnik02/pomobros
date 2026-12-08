import type { ErrorCode } from '@pomobros/protocol';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { loadCredentials, saveCredentials } from '../../realtime/credentials.ts';
import { fetchAnswering, problem } from '../../test/http.ts';
import { RoomPage } from './RoomPage.tsx';

// The room view opens a STOMP session; here it is a stand-in that exposes what it was given.
let rejectIdentity: ((code: ErrorCode) => void) | undefined;
vi.mock('./RoomView.tsx', () => ({
  RoomView: (props: {
    roomId: string;
    token: string;
    onCredentialsRejected: (code: ErrorCode) => void;
  }) => {
    rejectIdentity = props.onCredentialsRejected;
    return <p>{`room view ${props.roomId} ${props.token}`}</p>;
  },
}));

const ROOM_ID = '8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77';
const preview = {
  roomId: ROOM_ID,
  code: 'K7M2QX',
  mode: 'SYNCHRONOUS',
  participantCount: 1,
  capacity: 16,
  phase: null,
  strict: false,
  goalsEnabled: true,
};

function Location() {
  return <p data-testid="location">{useLocation().pathname}</p>;
}

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/r/:code" element={<RoomPage />} />
        <Route path="/" element={<p>lobby</p>} />
      </Routes>
      <Location />
    </MemoryRouter>,
  );
}

describe('RoomPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    rejectIdentity = undefined;
  });

  it('withoutIdentity_asksForANickname', async () => {
    vi.stubGlobal('fetch', fetchAnswering([200, preview]));
    renderAt('/r/K7M2QX');

    expect(screen.getByRole('status')).toHaveTextContent('Cargando…');
    expect(await screen.findByRole('heading', { name: 'Sala K7M2QX' })).toBeInTheDocument();
    expect(screen.getByLabelText('Tu apodo')).toBeInTheDocument();
  });

  it('withStoredIdentity_entersTheRoom', async () => {
    saveCredentials(ROOM_ID, { participantId: 'p', reconnectToken: 'pbt_ana' });
    vi.stubGlobal('fetch', fetchAnswering([200, preview]));
    renderAt('/r/K7M2QX');

    expect(await screen.findByText(`room view ${ROOM_ID} pbt_ana`)).toBeInTheDocument();
  });

  it('joining_storesTheIdentityAndEntersTheRoom', async () => {
    const access = {
      roomId: ROOM_ID,
      code: 'K7M2QX',
      joinUrl: 'x',
      participant: { participantId: 'p-lu', reconnectToken: 'pbt_lu' },
    };
    vi.stubGlobal('fetch', fetchAnswering([200, preview], [201, access]));
    renderAt('/r/K7M2QX');

    await userEvent.type(await screen.findByLabelText('Tu apodo'), 'Lu');
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(await screen.findByText(`room view ${ROOM_ID} pbt_lu`)).toBeInTheDocument();
    expect(loadCredentials(ROOM_ID)).toEqual(access.participant);
  });

  it('codeAsPeopleTypeIt_isReplacedByTheCanonicalOne', async () => {
    vi.stubGlobal('fetch', fetchAnswering([200, preview], [200, preview]));
    renderAt('/r/k7m2qx');

    expect(await screen.findByRole('heading', { name: 'Sala K7M2QX' })).toBeInTheDocument();
    expect(screen.getByTestId('location')).toHaveTextContent('/r/K7M2QX');
  });

  it('unknownRoom_isNotFound', async () => {
    vi.stubGlobal('fetch', fetchAnswering([404, problem(404, 'ROOM_NOT_FOUND')]));
    renderAt('/r/ZZZZZZ');

    expect(
      await screen.findByRole('heading', { name: /No encontramos esa sala/ }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Volver al inicio' })).toHaveAttribute('href', '/');
  });

  it('unreachableServer_canBeRetried', async () => {
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockRejectedValueOnce(new TypeError('offline'))
      .mockResolvedValueOnce(new Response(JSON.stringify(preview), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    renderAt('/r/K7M2QX');

    await userEvent.click(await screen.findByRole('button', { name: 'Reintentar' }));

    expect(await screen.findByLabelText('Tu apodo')).toBeInTheDocument();
  });

  it('rejectedIdentity_isForgottenAndTheNicknameAskedAgain', async () => {
    saveCredentials(ROOM_ID, { participantId: 'p', reconnectToken: 'pbt_old' });
    vi.stubGlobal('fetch', fetchAnswering([200, preview]));
    renderAt('/r/K7M2QX');
    await screen.findByText(/room view/);

    act(() => {
      rejectIdentity?.('INVALID_TOKEN');
    });

    expect(loadCredentials(ROOM_ID)).toBeNull();
    expect(screen.getByLabelText('Tu apodo')).toBeInTheDocument();
    expect(screen.getByText(/Tu acceso a la sala ya no es válido/)).toBeInTheDocument();
  });

  it('roomGoneWhileInside_isNotFound', async () => {
    saveCredentials(ROOM_ID, { participantId: 'p', reconnectToken: 'pbt_old' });
    vi.stubGlobal('fetch', fetchAnswering([200, preview]));
    renderAt('/r/K7M2QX');
    await screen.findByText(/room view/);

    act(() => {
      rejectIdentity?.('ROOM_NOT_FOUND');
    });

    expect(screen.getByRole('heading', { name: /No encontramos esa sala/ })).toBeInTheDocument();
  });
});
