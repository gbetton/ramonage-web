import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { notSignedIn, renderRoutes, signedInAdmin, stubApi } from '../../test/api';
import { RequireAdmin } from '../auth/RequireAdmin';
import { AppShell } from './AppShell';
import { WelcomePage } from './WelcomePage';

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
        children: [{ index: true, element: <WelcomePage /> }],
      },
    ],
    '/',
  );
}

describe('AppShell', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the instance, the signed-in account and the page', async () => {
    stubApi({
      'GET /me': () => Response.json(signedInAdmin),
      'GET /instance': () => Response.json({ id: 'test' }),
    });
    renderShell();

    expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(navigation).toHaveTextContent('admin@example.com');
    expect(await screen.findByText('Instance test')).toBeInTheDocument();
  });

  it('signs out and goes back to the sign-in screen', async () => {
    const fetchMock = stubApi({
      'GET /me': () => Response.json(signedInAdmin),
      'GET /instance': () => Response.json({ id: 'test' }),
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
