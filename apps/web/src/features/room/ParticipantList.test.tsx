import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { roomSnapshot } from '../../test/protocolFixtures.ts';
import { ParticipantList } from './ParticipantList.tsx';

const { participants, hostId } = roomSnapshot.payload;
const tomi = participants[1]?.participantId ?? '';

describe('ParticipantList', () => {
  it('marksTheHostAndYou', () => {
    render(<ParticipantList participants={participants} hostId={hostId} youId={tomi} />);

    expect(screen.getByRole('heading', { name: '2 participantes' })).toBeInTheDocument();
    const [ana, you] = screen.getAllByRole('listitem');
    expect(ana).toHaveTextContent('AnaAnfitrión');
    expect(you).toHaveTextContent('Tomi(vos)');
  });
});
