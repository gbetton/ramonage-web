import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { notSignedIn, renderRoutes, signedInAdmin, stubApi } from '../../test/api';
import { RequireAdmin } from '../auth/RequireAdmin';
import { AppShell } from './AppShell';

function renderShell() {
  return renderRoutes(
    [
      { path: '/connexion', element: <p>Écran de connexion</p> },
      {
        path: '/',
        element: (
          <RequireAdmin>
            <AppShell />
          </RequireAdmin>
        ),
        children: [
          { index: true, element: <h1>Page d'accueil</h1> },
          { path: 'clients', element: <h1>Page des clients</h1> },
          { path: 'rendez-vous', element: <h1>Page des rendez-vous</h1> },
          { path: 'demandes-de-rappel', element: <h1>Page des demandes de rappel</h1> },
          { path: 'historique', element: <h1>Page de l'historique</h1> },
          { path: 'administrateurs', element: <h1>Page des administrateurs</h1> },
          { path: 'donnees-de-test', element: <h1>Page des données de test</h1> },
        ],
      },
    ],
    '/',
  );
}

describe('AppShell', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the signed-in account and the page, without naming the instance', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
    });
    renderShell();

    expect(await screen.findByRole('heading', { name: "Page d'accueil" })).toBeInTheDocument();
    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(navigation).toHaveTextContent('admin@example.com');
    expect(navigation).not.toHaveTextContent(/instance/i);
  });

  it('leads to the customers page', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
    });
    const router = renderShell();

    await userEvent.click(await screen.findByRole('link', { name: 'Clients' }));

    expect(await screen.findByRole('heading', { name: 'Page des clients' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/clients');
    expect(screen.getByRole('link', { name: 'Clients' })).toHaveAttribute('aria-current', 'page');
  });

  it('leads to the appointments page', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
    });
    const router = renderShell();

    await userEvent.click(await screen.findByRole('link', { name: 'Rendez-vous' }));

    expect(await screen.findByRole('heading', { name: 'Page des rendez-vous' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/rendez-vous');
  });

  it('leads to the callback requests page', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
    });
    const router = renderShell();

    await userEvent.click(await screen.findByRole('link', { name: 'Demandes de rappel' }));

    expect(await screen.findByRole('heading', { name: 'Page des demandes de rappel' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/demandes-de-rappel');
  });

  it('leads to the history page', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
    });
    const router = renderShell();

    await userEvent.click(await screen.findByRole('link', { name: 'Historique' }));

    expect(await screen.findByRole('heading', { name: "Page de l'historique" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/historique');
  });

  it('leads to the administrators page', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
    });
    const router = renderShell();

    const link = await screen.findByRole('link', { name: 'Administrateurs' });
    expect(link).not.toHaveAttribute('aria-current');
    await userEvent.click(link);

    expect(await screen.findByRole('heading', { name: 'Page des administrateurs' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/administrateurs');
    expect(screen.getByRole('link', { name: 'Administrateurs' })).toHaveAttribute('aria-current', 'page');
  });

  it('leads to the test data page on the test instance only', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
      'GET /instance': () => Response.json({ id: 'test' }),
    });
    const router = renderShell();

    await userEvent.click(await screen.findByRole('link', { name: 'Données de test' }));

    expect(await screen.findByRole('heading', { name: 'Page des données de test' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/donnees-de-test');
  });

  it('has no test data page on the production instance', async () => {
    const fetchMock = stubApi({
      'GET /me': () => Response.json(signedInAdmin),
      'GET /instance': () => Response.json({ id: 'production' }),
    });
    renderShell();

    expect(await screen.findByRole('link', { name: 'Administrateurs' })).toBeInTheDocument();
    await vi.waitFor(() => {
      expect(fetchMock.mock.calls.some(([request]) => request.url.endsWith('/api/instance'))).toBe(true);
    });
    expect(screen.queryByRole('link', { name: 'Données de test' })).not.toBeInTheDocument();
  });

  it('signs out and goes back to the sign-in screen', async () => {
    const fetchMock = stubApi({
      'GET /me': () => Response.json(signedInAdmin),
      'POST /logout': () => new Response(null, { status: 204 }),
    });
    const router = renderShell();

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByText('Écran de connexion')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/connexion');
    expect(fetchMock.mock.calls.map(([request]) => `${request.method} ${new URL(request.url).pathname}`)).toContain(
      'POST /api/logout',
    );
  });

  it('is never shown to anybody who is not signed in', async () => {
    stubApi({ 'GET /me': notSignedIn });
    renderShell();

    expect(await screen.findByText('Écran de connexion')).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });
});
