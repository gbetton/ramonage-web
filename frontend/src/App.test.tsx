import { QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createQueryClient } from './api/queryClient';
import fr from './i18n/locales/fr.json';
import { noAnswer, notSignedIn, signedInAdmin, stubApi, type ApiResponses } from './test/api';

const signedInAs = (kind: string) => () => Response.json({ signedInAs: kind });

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
    window.history.replaceState(null, '', '/');
  });

  it.each(['nobody', 'customer'])('shows the public home page to %s, asking only who is signed in', async (kind) => {
    const fetchMock = await openSite('/', { 'GET /session': signedInAs(kind) });

    expect(await screen.findByRole('heading', homePageTitle)).toBeInTheDocument();
    expect(screen.getByText(fr.company.name)).toBeInTheDocument();
    await vi.waitFor(() => {
      expect(fetchMock).toHaveBeenCalled();
    });
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).pathname)).toEqual(['/api/session']);
    expect(window.location.pathname).toBe('/');
  });

  it.each([
    ['does not answer yet', noAnswer],
    ['cannot be reached', () => Promise.reject(new TypeError('Failed to fetch'))],
  ])('shows the home page even when the server %s', async (_, session) => {
    await openSite('/', { 'GET /session': session });

    expect(await screen.findByRole('heading', homePageTitle)).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('opens the app on the customers for a signed-in administrator', async () => {
    await openSite('/', {
      'GET /session': signedInAs('administrator'),
      'GET /me': () => Response.json(signedInAdmin),
    });

    expect(await screen.findByRole('navigation', { name: 'Navigation principale' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/clients');
    expect(screen.queryByRole('heading', homePageTitle)).not.toBeInTheDocument();
  });

  it('goes from the sign-in straight to the app, without the home page', async () => {
    const fetchMock = await openSite('/connexion', { 'GET /me': () => Response.json(signedInAdmin) });

    expect(await screen.findByRole('navigation', { name: 'Navigation principale' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/clients');
    // Only the home page asks it.
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).pathname)).not.toContain('/api/session');
  });

  it.each(['/clients', '/rendez-vous', '/administrateurs'])(
    'sends a visitor who opens %s to the sign-in of the administrators',
    async (path) => {
      await openSite(path, { 'GET /me': notSignedIn });

      expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
      expect(window.location.pathname).toBe('/connexion');
    },
  );
});
