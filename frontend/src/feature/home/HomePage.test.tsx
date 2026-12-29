import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import fr from '../../i18n/locales/fr.json';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { HomePage } from './HomePage';

function renderPage(company: ApiResponses[string], customerAccountOpen = false) {
  const fetchMock = stubApi({
    'GET /session': () => Response.json({ signedInAs: 'nobody', publicSiteOpen: true, customerAccountOpen }),
    'GET /company': company,
  });
  renderRoutes(
    [
      { path: '/', element: <HomePage appPath="/clients" customerSignInPath="/espace-client/connexion" /> },
      { path: '/espace-client/connexion', element: <p>Connexion du client</p> },
    ],
    '/',
  );
  return fetchMock;
}

describe('HomePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it.each([
    ['06 39 98 12 34', 'tel:0639981234'],
    ['+33 6 39 98 12 34', 'tel:+33639981234'],
  ])('offers to call the company at %s', async (phone, address) => {
    renderPage(() => Response.json({ phone }));

    const link = await screen.findByRole('link', { name: `Appeler le ${phone}` });
    expect(link).toHaveAttribute('href', address);
  });

  it('shows the name of the company without a link to the page itself', () => {
    renderPage(noAnswer);

    expect(screen.getByText(fr.company.name)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: fr.company.name })).not.toBeInTheDocument();
  });

  it('leads the customers to their sign-in while the customer accounts are open', async () => {
    renderPage(() => Response.json({}), true);

    await userEvent.click(await screen.findByRole('link', { name: 'Ouvrir mon espace client' }));

    expect(screen.getByText('Connexion du client')).toBeInTheDocument();
  });

  it('says nothing of the customer space while the customer accounts are closed', async () => {
    const fetchMock = renderPage(() => Response.json({ phone: '06 39 98 12 34' }));

    await screen.findByRole('link', { name: /Appeler/ });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(screen.queryByText('Déjà client ?')).not.toBeInTheDocument();
  });

  it.each<[string, ApiResponses[string]]>([
    ['no number is set', () => Response.json({})],
    ['the server fails', () => new Response(null, { status: 500 })],
    ['the server does not answer yet', noAnswer],
  ])('shows the page without a call button when %s', async (_, company) => {
    const fetchMock = renderPage(company);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });
    expect(screen.getByRole('heading', { name: 'Ramonage et nettoyage de toit' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Appeler/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
