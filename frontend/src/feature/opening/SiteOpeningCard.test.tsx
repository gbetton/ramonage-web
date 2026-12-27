import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { SiteOpeningCard } from './SiteOpeningCard';

/** A back end that keeps the opening, and the changes sent to it. */
function renderCard(initial: boolean, canChange: boolean, overrides: ApiResponses = {}) {
  let opening: unknown = { publicSite: initial, customerAccount: false };
  const sent: unknown[] = [];
  stubApi({
    'GET /site-opening': () => Response.json(opening),
    'PUT /site-opening': async (request) => {
      opening = await request.json();
      sent.push(opening);
      return Response.json(opening);
    },
    ...overrides,
  });
  renderRoutes([{ path: '/', element: <SiteOpeningCard canChange={canChange} /> }], '/');
  return sent;
}

const findSwitch = () => screen.findByRole('switch', { name: 'Ouvert aux visiteurs' });

describe('SiteOpeningCard', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it.each([
    [false, 'Ouvrir le site public ?', 'Ouvrir', /Les visiteurs voient la page d'accueil/],
    [true, 'Fermer le site public ?', 'Fermer', /Les visiteurs ne voient pas la page d'accueil/],
  ])('changes the opening from %s once confirmed', async (initial, title, confirm, description) => {
    const sent = renderCard(initial, true);
    const control = await findSwitch();
    expect(control).toHaveAttribute('aria-checked', String(initial));

    await userEvent.click(control);
    expect(sent).toEqual([]);
    await userEvent.click(within(screen.getByRole('dialog', { name: title })).getByRole('button', { name: confirm }));

    await vi.waitFor(() => {
      expect(control).toHaveAttribute('aria-checked', String(!initial));
    });
    expect(control).toHaveAccessibleDescription(description);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(sent).toEqual([{ publicSite: !initial, customerAccount: false }]);
  });

  it('changes nothing when cancelled', async () => {
    const sent = renderCard(false, true);
    await userEvent.click(await findSwitch());
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await findSwitch()).toHaveAttribute('aria-checked', 'false');
    expect(sent).toEqual([]);
  });

  it('tells in the dialog when the change failed, and leaves the switch as it was', async () => {
    renderCard(false, true, { 'PUT /site-opening': () => new Response(null, { status: 500 }) });
    await userEvent.click(await findSwitch());
    await userEvent.click(screen.getByRole('button', { name: 'Ouvrir' }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(
      "Le changement n'a pas abouti. Réessayez.",
    );
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(await findSwitch()).toHaveAttribute('aria-checked', 'false');
  });

  it.each([
    [true, 'Ouvert'],
    [false, 'Fermé'],
  ])('only shows the state to the other administrators (open: %s)', async (initial, state) => {
    renderCard(initial, false);

    expect(await screen.findByText(state)).toBeInTheDocument();
    expect(screen.getByText("Seul l'administrateur principal peut l'ouvrir ou le fermer.")).toBeInTheDocument();
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });

  it('tells when the state could not be loaded', async () => {
    renderCard(false, true, { 'GET /site-opening': () => new Response(null, { status: 500 }) });

    expect(await screen.findByRole('alert')).toHaveTextContent("L'état du site public n'a pas pu être chargé.");
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });
});
