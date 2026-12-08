import { render, screen } from '@testing-library/react';
import { axe } from 'jest-axe';
import { describe, expect, it } from 'vitest';
import { App } from './App.tsx';

describe('App', () => {
  it('shows the product name and tagline from the es catalog', () => {
    render(<App />);

    expect(screen.getByRole('heading', { level: 1, name: 'Pomobros' })).toBeInTheDocument();
    expect(screen.getByText('Pomodoro social para estudiar en grupo')).toBeInTheDocument();
  });

  it('has no detectable accessibility violations', async () => {
    const { container } = render(<App />);

    expect(await axe(container)).toHaveNoViolations();
  });
});
