import { QueryClientProvider } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Outlet } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createQueryClient } from './api/queryClient';
import { spaceCustomer } from './feature/customerspace/customerSpaceFixtures';
import fr from './i18n/locales/fr.json';
import { noAnswer, notSignedIn, signedInAdmin, stubApi, type ApiResponses } from './test/api';

const signedInAs = (kind: string) => () => Response.json({ signedInAs: kind, publicSiteOpen: true });
const closedSite = (kind: string) => () => Response.json({ signedInAs: kind, publicSiteOpen: false });

/** Opens the site at the given address: the router reads it when the module of the app loads. */
async function openSite(path: string, responses: ApiResponses) {
  const fetchMock = stubApi(responses);
  window.history.replaceState(null, '', path);
  const { App } = await import('./App');
  render(
    <QueryClientProvider client={createQueryClient()}>
      <App />
    </QueryClientProvider>,
  );
  return fetchMock;
}

const homePageTitle = { name: 'Ramonage et nettoyage de toit' };

describe('App', () => {
  beforeEach(() => {
    vi.resetModules();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    vi.doUnmock('./publicSite');
    vi.doUnmock('./customerSpace');
    vi.doUnmock('./adminApp');
    window.history.replaceState(null, '', '/');
  });

  it.each(['nobody', 'customer'])('shows the public home page to %s, asking only the public routes', async (kind) => {
    const fetchMock = await openSite('/', { 'GET /session': signedInAs(kind) });

    expect(await screen.findByRole('heading', homePageTitle)).toBeInTheDocument();
    expect(screen.getByText(fr.company.name)).toBeInTheDocument();
    await vi.waitFor(() => {
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).pathname)).toEqual([
      '/api/session',
      '/api/company',
    ]);
    expect(window.location.pathname).toBe('/');
  });

  it('waits for the server to tell that the public site is open, under the name of the company', async () => {
    await openSite('/', { 'GET /session': noAnswer });

    expect(await screen.findByRole('status')).toHaveTextContent('Chargement…');
    expect(screen.getByText(fr.company.name)).toBeInTheDocument();
    expect(screen.queryByRole('heading', homePageTitle)).not.toBeInTheDocument();
  });

  it('sends a visitor to the sign-in of the administrators while the public site is closed', async () => {
    const fetchMock = await openSite('/', { 'GET /session': closedSite('nobody'), 'GET /me': notSignedIn });

    expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/connexion');
    expect(screen.queryByRole('link', { name: "Retour à l'accueil" })).not.toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).pathname)).not.toContain('/api/company');
  });

  it.each([
    ['open', signedInAs('administrator')],
    ['closed', closedSite('administrator')],
  ])('opens the app on the customers for a signed-in administrator, with the public site %s', async (_, session) => {
    await openSite('/', {
      'GET /session': session,
      'GET /me': () => Response.json(signedInAdmin),
    });

    expect(await screen.findByRole('navigation', { name: 'Navigation principale' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/clients');
    expect(screen.queryByRole('heading', homePageTitle)).not.toBeInTheDocument();
  });

  it('leads from the home page to the sign-in of the administrators', async () => {
    await openSite('/', { 'GET /session': signedInAs('nobody'), 'GET /me': notSignedIn });

    await userEvent.click(await screen.findByRole('link', { name: 'Accès administrateur' }));

    expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/connexion');
  });

  describe.each([
    { name: 'Mentions légales', path: '/mentions-legales' },
    { name: 'Politique de confidentialité', path: '/confidentialite' },
  ])('the page "$name"', ({ name, path }) => {
    it('opens at its top from the home page, signed out, and leads back', async () => {
      const scrollTo = vi.spyOn(window, 'scrollTo');
      await openSite('/', { 'GET /session': signedInAs('nobody') });
      await userEvent.click(await screen.findByRole('link', { name }));

      expect(await screen.findByRole('heading', { name })).toBeInTheDocument();
      expect(window.location.pathname).toBe(path);
      expect(scrollTo).toHaveBeenLastCalledWith(0, 0);

      await userEvent.click(screen.getByRole('link', { name: 'Retour' }));
      expect(await screen.findByRole('heading', homePageTitle)).toBeInTheDocument();
    });

    it('stays closed with the public site', async () => {
      await openSite(path, { 'GET /session': closedSite('nobody'), 'GET /me': notSignedIn });

      expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
      expect(screen.queryByRole('heading', { name })).not.toBeInTheDocument();
    });
  });

  it('goes from the sign-in straight to the app, without the home page', async () => {
    await openSite('/connexion', { 'GET /me': () => Response.json(signedInAdmin) });

    expect(await screen.findByRole('navigation', { name: 'Navigation principale' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/clients');
  });

  it.each(['/clients', '/rendez-vous', '/administrateurs'])(
    'sends a visitor who opens %s to the sign-in of the administrators',
    async (path) => {
      await openSite(path, { 'GET /me': notSignedIn });

      expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
      expect(window.location.pathname).toBe('/connexion');
    },
  );

  it.each([
    ['/espace-client/connexion', 'Se connecter'],
    ['/espace-client/mot-de-passe', 'Activer mon compte'],
    ['/espace-client/mot-de-passe#token', 'Choisir votre mot de passe'],
    ['/espace-client/mot-de-passe-oublie', 'Mot de passe oublié'],
    ['/espace-client/mot-de-passe-oublie#token', 'Choisir votre mot de passe'],
  ])('opens %s without downloading the other areas, while the customer accounts are open', async (path, title) => {
    const download = vi.fn(() => ({}));
    vi.doMock('./adminApp', download);
    vi.doMock('./publicSite', download);
    await openSite(path, {
      'GET /session': () => Response.json({ signedInAs: 'nobody', publicSiteOpen: true, customerAccountOpen: true }),
    });

    expect(await screen.findByRole('heading', { name: title })).toBeInTheDocument();
    expect(download).not.toHaveBeenCalled();
  });

  it('signs a customer in and out, and closes their space with the session', async () => {
    let signedInAs = 'nobody';
    const answer = (kind: string) => () => {
      signedInAs = kind;
      return new Response(null, { status: 204 });
    };
    const fetchMock = await openSite('/espace-client', {
      'GET /session': () => Response.json({ signedInAs, publicSiteOpen: true, customerAccountOpen: true }),
      'GET /instance': () => Response.json({ id: 'test' }),
      'POST /customer-sign-in': answer('customer'),
      'GET /customer-space/me': () => Response.json(spaceCustomer),
      'POST /logout': answer('nobody'),
    });

    await userEvent.type(await screen.findByLabelText('Adresse e-mail'), 'camille@example.com');
    expect(window.location.pathname).toBe('/espace-client/connexion');
    await userEvent.type(screen.getByLabelText('Mot de passe'), 'Ramonage7{Enter}');
    expect(await screen.findByRole('heading', { name: 'Bonjour Camille Durand' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/espace-client');

    await userEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));
    expect(await screen.findByRole('heading', { name: 'Se connecter' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/espace-client/connexion');
    expect(fetchMock.mock.calls.filter(([request]) => request.url.endsWith('/customer-space/me'))).toHaveLength(1);
  });

  it('tells a customer that their account is deleted, then closes their space', async () => {
    let signedInAs = 'customer';
    await openSite('/espace-client', {
      'GET /session': () => Response.json({ signedInAs, publicSiteOpen: true, customerAccountOpen: true }),
      'GET /customer-space/me': () => Response.json({ ...spaceCustomer, nextAppointment: undefined }),
      'DELETE /customer-space/account': () => {
        signedInAs = 'nobody';
        return new Response(null, { status: 204 });
      },
    });

    await userEvent.click(await screen.findByRole('button', { name: 'Supprimer mon compte' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Supprimer mon compte' }));
    expect(await screen.findByRole('heading', { name: 'Votre compte est supprimé' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/espace-client/compte-supprime');

    await userEvent.click(screen.getByRole('link', { name: "Retour à l'accueil" }));
    await userEvent.click(await screen.findByRole('link', { name: 'Mon espace client' }));
    expect(await screen.findByRole('heading', { name: 'Se connecter' })).toBeInTheDocument();
  });

  it('leads a signed-in customer who changed their password to the sign-in, not to their closed space', async () => {
    await openSite('/espace-client/mot-de-passe-oublie#token', {
      'GET /session': () => Response.json({ signedInAs: 'customer', publicSiteOpen: true, customerAccountOpen: true }),
      'GET /instance': () => Response.json({ id: 'test' }),
      'POST /customer-sign-in/password': () => new Response(null, { status: 204 }),
    });

    await userEvent.type(await screen.findByLabelText('Mot de passe'), 'Ramonage7');
    await userEvent.type(screen.getByLabelText('Le même, une seconde fois'), 'Ramonage7{Enter}');
    await userEvent.click(await screen.findByRole('link', { name: 'Se connecter' }));

    expect(await screen.findByRole('heading', { name: 'Se connecter' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/espace-client/connexion');
  });

  it('shows the home page instead of the customer space while the customer accounts are closed', async () => {
    await openSite('/espace-client/connexion', { 'GET /session': signedInAs('nobody') });

    expect(await screen.findByRole('heading', homePageTitle)).toBeInTheDocument();
    expect(window.location.pathname).toBe('/');
  });

  it('shows the home page without downloading the app of the administrators', async () => {
    const download = vi.fn(() => ({}));
    vi.doMock('./adminApp', download);
    await openSite('/', { 'GET /session': signedInAs('nobody') });

    expect(await screen.findByRole('heading', homePageTitle)).toBeInTheDocument();
    expect(download).not.toHaveBeenCalled();
  });

  it('tells that the app of the administrators is loading while it downloads', async () => {
    vi.doMock('./adminApp', () => new Promise(() => undefined));
    await openSite('/clients', {});

    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
    expect(screen.getByText('Ramonage Gestion')).toBeInTheDocument();
  });

  it.each([
    ['public site', './publicSite', '/', fr.company.name],
    ['customer space', './customerSpace', '/espace-client/connexion', fr.company.name],
    ['app of the administrators', './adminApp', '/clients', 'Ramonage Gestion'],
  ])('offers to reload the page when the %s cannot be downloaded', async (_, area, path, name) => {
    vi.doMock(area, () => Promise.reject(new TypeError('Failed to fetch dynamically imported module')));
    await openSite(path, {});

    expect(await screen.findByRole('alert')).toHaveTextContent('Page impossible à charger');
    expect(screen.getByText(name)).toBeInTheDocument();

    const reload = vi.fn();
    vi.stubGlobal('location', { reload });
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(reload).toHaveBeenCalledOnce();
  });

  it.each([
    ['an unknown address', '/inconnue', () => null, '404 Not Found'],
    [
      'a screen that fails',
      '/',
      () => {
        throw new Error('Broken screen');
      },
      'Broken screen',
    ],
  ])('does not take %s for a failed download', async (_, path, HomePage, message) => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    vi.doMock('./publicSite', () => ({ HomePage, RequirePublicSite: Outlet }));
    await openSite(path, {});

    expect(await screen.findByRole('heading', { name: new RegExp(message) })).toBeInTheDocument();
    expect(screen.queryByText('Page impossible à charger')).not.toBeInTheDocument();
  });
});
