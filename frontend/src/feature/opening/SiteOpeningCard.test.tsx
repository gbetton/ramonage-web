import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { SiteOpeningCard } from './SiteOpeningCard';
import type { SiteOpening } from './useSiteOpening';

const allClosed: SiteOpening = { publicSite: false, customerAccount: false };
const siteOnly: SiteOpening = { publicSite: true, customerAccount: false };
const allOpen: SiteOpening = { publicSite: true, customerAccount: true };
const accountKept: SiteOpening = { publicSite: false, customerAccount: true };

/** A back end that keeps the opening, and the changes sent to it. */
function renderCard(initial: SiteOpening, canChange: boolean, overrides: ApiResponses = {}) {
  let opening: unknown = initial;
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

const findSwitch = (name: string) => screen.findByRole('switch', { name });

describe('SiteOpeningCard', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it.each([
    ['Site public', allClosed, 'Ouvrir le site public ?', 'Ouvrir', siteOnly, /Les visiteurs voient la page d'accueil/],
    ['Site public', siteOnly, 'Fermer le site public ?', 'Fermer', allClosed, /Les visiteurs ne voient pas/],
    ['Compte client', siteOnly, 'Ouvrir le compte client ?', 'Ouvrir', allOpen, /Les clients peuvent se connecter/],
    ['Compte client', allOpen, 'Fermer le compte client ?', 'Fermer', siteOnly, /ne propose pas de se connecter/],
  ])('changes "%s" from %o once confirmed', async (name, initial, title, confirm, expected, description) => {
    const sent = renderCard(initial, true);
    const control = await findSwitch(name);
    const wasOpen = control.getAttribute('aria-checked') === 'true';

    await userEvent.click(control);
    expect(sent).toEqual([]);
    await userEvent.click(within(screen.getByRole('dialog', { name: title })).getByRole('button', { name: confirm }));

    await vi.waitFor(() => {
      expect(control).toHaveAttribute('aria-checked', String(!wasOpen));
    });
    expect(control).toHaveAccessibleDescription(description);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(sent).toEqual([expected]);
  });

  it('closes the customer account with the public site, and opens it again with it', async () => {
    const sent = renderCard(allOpen, true);
    const site = await findSwitch('Site public');
    const account = await findSwitch('Compte client');

    await userEvent.click(site);
    expect(screen.getByRole('dialog')).toHaveTextContent('Le compte client sera fermé aussi');
    await userEvent.click(screen.getByRole('button', { name: 'Fermer' }));

    await vi.waitFor(() => {
      expect(account).toBeDisabled();
    });
    expect(account).toHaveAttribute('aria-checked', 'false');
    expect(account).toHaveAccessibleDescription(/Il rouvrira avec lui/);

    await userEvent.click(site);
    expect(screen.getByRole('dialog')).toHaveTextContent('Le compte client rouvrira aussi.');
    await userEvent.click(screen.getByRole('button', { name: 'Ouvrir' }));

    await vi.waitFor(() => {
      expect(account).toHaveAttribute('aria-checked', 'true');
    });
    expect(sent).toEqual([accountKept, allOpen]);
  });

  it('asks to open the public site before the customer account', async () => {
    renderCard(allClosed, true);
    const account = await findSwitch('Compte client');

    expect(account).toBeDisabled();
    expect(account).toHaveAccessibleDescription(/Ouvrez d'abord le site public/);
    await userEvent.click(await findSwitch('Site public'));
    expect(screen.getByRole('dialog')).not.toHaveTextContent('compte client');
  });

  it('changes nothing when cancelled', async () => {
    const sent = renderCard(allClosed, true);
    await userEvent.click(await findSwitch('Site public'));
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await findSwitch('Site public')).toHaveAttribute('aria-checked', 'false');
    expect(sent).toEqual([]);
  });

  it('tells in the dialog when the change failed, and leaves the switch as it was', async () => {
    renderCard(siteOnly, true, { 'PUT /site-opening': () => new Response(null, { status: 500 }) });
    await userEvent.click(await findSwitch('Compte client'));
    await userEvent.click(screen.getByRole('button', { name: 'Ouvrir' }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(
      "Le changement n'a pas abouti. Réessayez.",
    );
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(await findSwitch('Compte client')).toHaveAttribute('aria-checked', 'false');
  });

  it.each([
    [allClosed, ['Fermé', 'Fermé']],
    [siteOnly, ['Ouvert', 'Fermé']],
    [allOpen, ['Ouvert', 'Ouvert']],
    [accountKept, ['Fermé', 'Fermé']],
  ])('only shows the state to the other administrators: %o', async (initial, states) => {
    renderCard(initial, false);

    const shown = await screen.findAllByText(/^(Ouvert|Fermé)$/);
    expect(shown.map((tag) => tag.textContent)).toEqual(states);
    expect(screen.getByText("Seul l'administrateur principal peut les ouvrir ou les fermer.")).toBeInTheDocument();
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });

  it('tells when the state could not be loaded', async () => {
    renderCard(allClosed, true, { 'GET /site-opening': () => new Response(null, { status: 500 }) });

    expect(await screen.findByRole('alert')).toHaveTextContent("L'ouverture aux visiteurs n'a pas pu être chargée.");
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });
});
