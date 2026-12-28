import { screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { RequireCustomerAccount } from './RequireCustomerAccount';

function renderCustomerPage(customerAccountOpen: boolean) {
  stubApi({
    'GET /session': () => Response.json({ signedInAs: 'nobody', publicSiteOpen: true, customerAccountOpen }),
  });
  return renderRoutes(
    [
      { path: '/', element: <p>Accueil</p> },
      {
        path: '/espace-client/connexion',
        element: (
          <RequireCustomerAccount homePath="/">
            <p>Page du client</p>
          </RequireCustomerAccount>
        ),
      },
    ],
    '/espace-client/connexion',
  );
}

describe('RequireCustomerAccount', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the page while the customer accounts are open', async () => {
    renderCustomerPage(true);

    expect(await screen.findByText('Page du client')).toBeInTheDocument();
  });

  it('leads to the home page while they are closed, without showing the page', async () => {
    const router = renderCustomerPage(false);

    expect(await screen.findByText('Accueil')).toBeInTheDocument();
    expect(screen.queryByText('Page du client')).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });
});
