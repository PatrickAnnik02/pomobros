import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { axe } from 'jest-axe';
import { MemoryRouter, Route, Routes, useParams } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { loadCredentials } from '../../realtime/credentials.ts';
import { fetchAnswering, problem } from '../../test/http.ts';
import { CreateRoomForm } from './CreateRoomForm.tsx';

const access = {
  roomId: '8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77',
  code: 'K7M2QX',
  joinUrl: 'http://localhost:5173/r/K7M2QX',
  participant: { participantId: 'p-ana', reconnectToken: 'pbt_ana' },
};

function RoomStub() {
  const { code } = useParams();
  return <p>{`room ${code ?? ''}`}</p>;
}

function renderForm() {
  return render(
    <MemoryRouter>
      <Routes>
        <Route path="/" element={<CreateRoomForm />} />
        <Route path="/r/:code" element={<RoomStub />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('CreateRoomForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('createdRoom_isEnteredAsHost', async () => {
    const fetchMock = fetchAnswering([201, access]);
    vi.stubGlobal('fetch', fetchMock);
    renderForm();

    await userEvent.type(screen.getByLabelText('Tu apodo'), 'Ana');
    await userEvent.selectOptions(screen.getByLabelText('Micro-meta'), 'Sin micro-meta');
    await userEvent.clear(screen.getByLabelText('Foco (minutos)'));
    await userEvent.type(screen.getByLabelText('Foco (minutos)'), '50');
    await userEvent.click(screen.getByLabelText('Modo estricto'));
    await userEvent.type(
      screen.getByLabelText('Link de la llamada o del documento (opcional)'),
      'https://discord.gg/abc123',
    );
    await userEvent.click(screen.getByRole('button', { name: 'Crear sala' }));

    expect(await screen.findByText('room K7M2QX')).toBeInTheDocument();
    expect(loadCredentials(access.roomId)).toEqual(access.participant);
    const body: unknown = JSON.parse(fetchMock.mock.calls[0]?.[1]?.body as string);
    expect(body).toEqual({
      nickname: 'Ana',
      settings: {
        planningMs: 0,
        focusMs: 3_000_000,
        shortBreakMs: 300_000,
        longBreakMs: 900_000,
        longBreakEvery: 4,
        targetCycles: null,
        strict: true,
        externalLink: 'https://discord.gg/abc123',
      },
    });
  });

  it('fieldErrors_areShownNextToTheirField', async () => {
    vi.stubGlobal(
      'fetch',
      fetchAnswering([
        400,
        problem(400, 'VALIDATION_FAILED', [
          { field: 'settings.externalLink', code: 'INVALID_EXTERNAL_LINK' },
        ]),
      ]),
    );
    renderForm();

    await userEvent.type(screen.getByLabelText('Tu apodo'), 'Ana');
    await userEvent.click(screen.getByRole('button', { name: 'Crear sala' }));

    const link = screen.getByLabelText('Link de la llamada o del documento (opcional)');
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(link).toHaveAttribute('aria-invalid', 'true');
    expect(link).toHaveAccessibleDescription(/Solo links https/);
    expect(screen.getByRole('button', { name: 'Crear sala' })).toBeEnabled();
  });

  it('unreachableServer_isReported', async () => {
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new TypeError('offline')));
    renderForm();

    await userEvent.type(screen.getByLabelText('Tu apodo'), 'Ana');
    await userEvent.click(screen.getByRole('button', { name: 'Crear sala' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'No pudimos comunicarnos con el servidor',
    );
  });

  it('hasNoDetectableAccessibilityViolations', async () => {
    const { container } = renderForm();

    expect(await axe(container)).toHaveNoViolations();
  });
});
