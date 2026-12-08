import type { RoomPreview } from '@pomobros/protocol';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { axe } from 'jest-axe';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { fetchAnswering, problem } from '../../test/http.ts';
import { JoinRoomForm } from './JoinRoomForm.tsx';

const preview: RoomPreview = {
  roomId: '8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77',
  code: 'K7M2QX',
  mode: 'SYNCHRONOUS',
  participantCount: 3,
  capacity: 16,
  phase: 'FOCUS',
  strict: true,
  goalsEnabled: true,
};

async function join(nickname: string) {
  await userEvent.type(screen.getByLabelText('Tu apodo'), nickname);
  await userEvent.click(screen.getByRole('button', { name: 'Entrar' }));
}

describe('JoinRoomForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('showsThePreview', () => {
    render(<JoinRoomForm preview={preview} onJoined={vi.fn()} />);

    expect(screen.getByRole('heading', { level: 1, name: 'Sala K7M2QX' })).toBeInTheDocument();
    expect(screen.getByText('3 de 16 personas')).toBeInTheDocument();
    expect(screen.getByText('Foco')).toBeInTheDocument();
    expect(screen.getByText('Modo estricto')).toBeInTheDocument();
    expect(screen.getByText('Con micro-meta')).toBeInTheDocument();
  });

  it('joined_handsOverTheNewIdentity', async () => {
    const access = {
      roomId: preview.roomId,
      code: 'K7M2QX',
      joinUrl: 'x',
      participant: { participantId: 'p', reconnectToken: 'pbt_x' },
    };
    vi.stubGlobal('fetch', fetchAnswering([201, access]));
    const onJoined = vi.fn();
    render(<JoinRoomForm preview={preview} onJoined={onJoined} />);

    await join('Lu');

    await vi.waitFor(() => {
      expect(onJoined).toHaveBeenCalledWith(access);
    });
  });

  it('nicknameTaken_isShownOnTheNickname', async () => {
    vi.stubGlobal('fetch', fetchAnswering([409, problem(409, 'NICKNAME_TAKEN')]));
    render(<JoinRoomForm preview={preview} onJoined={vi.fn()} />);

    await join('Ana');

    const nickname = screen.getByLabelText('Tu apodo');
    await vi.waitFor(() => {
      expect(nickname).toHaveAttribute('aria-invalid', 'true');
    });
    expect(nickname).toHaveAccessibleDescription('Ese apodo ya está en uso en esta sala.');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('fullRoom_isReportedForTheWholeForm', async () => {
    vi.stubGlobal('fetch', fetchAnswering([409, problem(409, 'ROOM_FULL')]));
    render(<JoinRoomForm preview={preview} onJoined={vi.fn()} />);

    await join('Lu');

    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.getByLabelText('Tu apodo')).toHaveAttribute('aria-invalid', 'false');
  });

  it('rejectedIdentity_explainsWhyItAsksAgain', () => {
    render(<JoinRoomForm preview={preview} notice="INVALID_TOKEN" onJoined={vi.fn()} />);

    expect(screen.getByText(/Elegí un apodo para volver a entrar/)).toBeInTheDocument();
  });

  it('hasNoDetectableAccessibilityViolations', async () => {
    const { container } = render(<JoinRoomForm preview={preview} onJoined={vi.fn()} />);

    expect(await axe(container)).toHaveNoViolations();
  });
});
