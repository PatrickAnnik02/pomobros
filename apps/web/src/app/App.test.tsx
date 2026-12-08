import { render, screen } from '@testing-library/react';
import { axe } from 'jest-axe';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import { AppRoutes } from './App.tsx';

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AppRoutes />
    </MemoryRouter>,
  );
}

describe('App', () => {
  it('lobby_offersToCreateAndToJoin', () => {
    renderAt('/');

    expect(screen.getByRole('heading', { level: 1, name: 'Pomobros' })).toBeInTheDocument();
    expect(screen.getByText('Pomodoro social para estudiar en grupo')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Crear una sala' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Unirse a una sala' })).toBeInTheDocument();
  });

  it('unknownPage_isNotFound', () => {
    renderAt('/nope');

    expect(screen.getByRole('heading', { name: 'Esta página no existe.' })).toBeInTheDocument();
  });

  it('lobby_hasNoDetectableAccessibilityViolations', async () => {
    const { container } = renderAt('/');

    expect(await axe(container)).toHaveNoViolations();
  });
});
