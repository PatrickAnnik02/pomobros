import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { axe } from 'jest-axe';
import { describe, expect, it } from 'vitest';
import { ExternalLinkButton } from './ExternalLinkButton.tsx';

const link = {
  url: 'https://www.xn--estudio-9za.example/sala?id=1',
  displayHost: 'xn--estudio-9za.example',
};

describe('ExternalLinkButton (SPEC §5.5)', () => {
  it('showsTheDomainOnTheButton', () => {
    render(<ExternalLinkButton link={link} />);

    expect(
      screen.getByRole('button', { name: 'Abrir link · xn--estudio-9za.example' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('confirmation_showsTheFullAsciiHostAndTheUrl', async () => {
    render(<ExternalLinkButton link={link} />);
    await userEvent.click(screen.getByRole('button', { name: /Abrir link/ }));

    const dialog = screen.getByRole('dialog', { name: '¿Abrir el link de la sala?' });
    expect(dialog).toHaveTextContent('www.xn--estudio-9za.example');
    expect(dialog).toHaveTextContent(link.url);
  });

  it('opensInANewTabWithoutOpenerNorReferrer', async () => {
    render(<ExternalLinkButton link={link} />);
    await userEvent.click(screen.getByRole('button', { name: /Abrir link/ }));

    const open = screen.getByRole('link', { name: 'Abrir' });
    expect(open).toHaveAttribute('href', link.url);
    expect(open).toHaveAttribute('target', '_blank');
    expect(open).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('cancel_closesTheConfirmation', async () => {
    render(<ExternalLinkButton link={link} />);
    await userEvent.click(screen.getByRole('button', { name: /Abrir link/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('hasNoDetectableAccessibilityViolations', async () => {
    const { container } = render(<ExternalLinkButton link={link} />);
    await userEvent.click(screen.getByRole('button', { name: /Abrir link/ }));

    expect(await axe(container)).toHaveNoViolations();
  });
});
