import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { axe } from 'jest-axe';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { FakeStompClient } from '../../test/fakeStompClient.ts';
import {
  commandRejected,
  participantJoined,
  phaseChangedDeadline,
  ROOM_ID,
  roomSnapshot,
} from '../../test/protocolFixtures.ts';
import { RoomView } from './RoomView.tsx';

const PRIVATE = '/user/queue/rooms/';
const TOPIC = '/topic/rooms/';

function renderRoom() {
  const clients: FakeStompClient[] = [];
  const onCredentialsRejected = vi.fn();
  const view = render(
    <MemoryRouter>
      <RoomView
        roomId={ROOM_ID}
        token="pbt_token"
        onCredentialsRejected={onCredentialsRejected}
        createClient={(config) => {
          const client = new FakeStompClient(config);
          clients.push(client);
          return client;
        }}
        clock={{ now: () => roomSnapshot.serverTimeMs }}
      />
    </MemoryRouter>,
  );
  // StrictMode is not on here: one effect run, one client.
  const client = () => {
    const last = clients.at(-1);
    if (last === undefined) throw new Error('no STOMP client was created');
    return last;
  };
  const server = (run: () => void) => {
    act(run);
  };
  return { ...view, client, server, onCredentialsRejected };
}

describe('RoomView', () => {
  it('waitsForTheSnapshot', () => {
    renderRoom();

    expect(screen.getByRole('status')).toHaveTextContent('Conectando con la sala…');
  });

  it('snapshot_showsTheClockParticipantsAndLink', () => {
    const { client, server } = renderRoom();
    server(() => {
      client().connect();
      client().deliver(PRIVATE, roomSnapshot);
    });

    expect(screen.getByRole('heading', { level: 1, name: 'Sala K7M2QX' })).toBeInTheDocument();
    expect(screen.getByText('00:01')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: '2 participantes' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Abrir link · discord.gg' })).toBeInTheDocument();
  });

  it('events_updateTheView', () => {
    const { client, server } = renderRoom();
    server(() => {
      client().connect();
      client().deliver(PRIVATE, roomSnapshot);
      client().deliver(TOPIC, phaseChangedDeadline);
      client().deliver(TOPIC, participantJoined);
    });

    expect(screen.getByText('Foco')).toBeInTheDocument();
    expect(screen.getByText('Lu')).toBeInTheDocument();
  });

  it('host_controlsTheClock', async () => {
    const { client, server } = renderRoom();
    server(() => {
      client().connect();
      client().deliver(PRIVATE, roomSnapshot);
    });

    await userEvent.click(screen.getByRole('button', { name: 'Pausar' }));

    expect(client().commandsTo('timer.pause')).toHaveLength(1);
  });

  it('rejection_isShownTranslated', async () => {
    const { client, server } = renderRoom();
    server(() => {
      client().connect();
      client().deliver(PRIVATE, roomSnapshot);
      client().deliver(PRIVATE, commandRejected);
    });

    expect(screen.getByRole('alert')).toHaveTextContent(
      'En modo estricto no se puede hacer eso durante el foco.',
    );
    await userEvent.click(screen.getByRole('button', { name: 'Cerrar' }));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('disconnected_keepsTheLastStateWithTheControlsDisabled', () => {
    const { client, server } = renderRoom();
    server(() => {
      client().connect();
      client().deliver(PRIVATE, roomSnapshot);
      client().close();
    });

    expect(screen.getByText('Sin conexión con la sala. Reintentando…')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Pausar' })).toBeDisabled();
  });

  it('rejectedIdentity_isReported', () => {
    const { client, server, onCredentialsRejected } = renderRoom();
    server(() => {
      client().error('INVALID_TOKEN');
    });

    expect(onCredentialsRejected).toHaveBeenCalledWith('INVALID_TOKEN');
  });

  it('otherConnectionError_isShownWithAWayBack', () => {
    const { client, server } = renderRoom();
    server(() => {
      client().error('UNSUPPORTED_PROTOCOL_VERSION');
    });

    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Volver al inicio' })).toHaveAttribute('href', '/');
  });

  it('hasNoDetectableAccessibilityViolations', async () => {
    const { client, server, container } = renderRoom();
    server(() => {
      client().connect();
      client().deliver(PRIVATE, roomSnapshot);
    });

    expect(await axe(container)).toHaveNoViolations();
  });
});
