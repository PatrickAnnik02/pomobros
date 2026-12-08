import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useParams } from 'react-router';
import { describe, expect, it } from 'vitest';
import { JoinByCodeForm } from './JoinByCodeForm.tsx';

function RoomStub() {
  return <p>{`room ${useParams().code ?? ''}`}</p>;
}

describe('JoinByCodeForm', () => {
  it.each([
    ['k7m2qx', 'room k7m2qx'],
    ['https://pomobros.app/r/K7M2QX', 'room K7M2QX'],
  ])('%s_goesToTheRoom', async (input, room) => {
    render(
      <MemoryRouter>
        <Routes>
          <Route path="/" element={<JoinByCodeForm />} />
          <Route path="/r/:code" element={<RoomStub />} />
        </Routes>
      </MemoryRouter>,
    );

    await userEvent.type(screen.getByLabelText('Código o link de la sala'), input);
    await userEvent.click(screen.getByRole('button', { name: 'Buscar sala' }));

    expect(await screen.findByText(room)).toBeInTheDocument();
  });
});
