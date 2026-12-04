import { screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { notSignedIn, renderRoutes, signedInAdmin, stubApi } from '../../test/api';
import { RequireAdmin } from './RequireAdmin';

function renderProtectedPage() {
  return renderRoutes(
    [
      { path: '/connexion', element: <p>Écran de connexion</p> },
      {
        path: '/',
        element: (
          <RequireAdmin>
            <p>Page protégée</p>
          </RequireAdmin>
        ),
      },
    ],
    '/',
  );
}

describe('RequireAdmin', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the page to a signed-in administrator', async () => {
    stubApi({ 'GET /me': () => Response.json(signedInAdmin) });
    renderProtectedPage();

    expect(await screen.findByText('Page protégée')).toBeInTheDocument();
  });

  it('sends anybody else to the sign-in screen', async () => {
    stubApi({ 'GET /me': notSignedIn });
    const router = renderProtectedPage();

    expect(await screen.findByText('Écran de connexion')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/connexion');
  });
});
