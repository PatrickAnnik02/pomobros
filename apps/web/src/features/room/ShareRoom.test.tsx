import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ShareRoom } from './ShareRoom.tsx';

/** jsdom has no clipboard: each test sets the one it needs. */
function setClipboard(clipboard: Pick<Clipboard, 'writeText'> | undefined) {
  Object.defineProperty(navigator, 'clipboard', { value: clipboard, configurable: true });
}

describe('ShareRoom', () => {
  afterEach(() => {
    setClipboard(undefined);
  });

  it('copiesTheLinkOfThisOrigin', async () => {
    const writeText = vi.fn<(text: string) => Promise<void>>().mockResolvedValue(undefined);
    render(<ShareRoom code="K7M2QX" />);
    setClipboard({ writeText }); // after render: user-event installs its own clipboard on setup

    await userEvent.click(screen.getByRole('button', { name: 'Copiar link' }));

    expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/r/K7M2QX`);
    expect(screen.getByRole('status')).toHaveTextContent('Link copiado.');
  });

  it('withoutClipboard_showsTheLink', async () => {
    render(<ShareRoom code="K7M2QX" />);

    await userEvent.click(screen.getByRole('button', { name: 'Copiar link' }));

    expect(screen.getByRole('status')).toHaveTextContent(`${window.location.origin}/r/K7M2QX`);
  });
});
