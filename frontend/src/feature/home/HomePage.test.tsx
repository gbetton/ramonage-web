import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import fr from '../../i18n/locales/fr.json';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { HomePage } from './HomePage';

function renderPage(company: ApiResponses[string], { customerAccountOpen = false, url = '/' } = {}) {
  const fetchMock = stubApi({
    'GET /session': () => Response.json({ signedInAs: 'nobody', publicSiteOpen: true, customerAccountOpen }),
    'GET /company': company,
  });
  const router = renderRoutes(
    [
      { path: '/', element: <HomePage appPath="/clients" customerSignInPath="/espace-client/connexion" /> },
      { path: '/espace-client/connexion', element: <p>Connexion du client</p> },
    ],
    url,
  );
  return { fetchMock, router };
}

const appointment = () => screen.getByRole('link', { name: 'Prendre un rendez-vous' });

describe('HomePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the company, without a link to the page itself nor its number', async () => {
    const { fetchMock } = renderPage(() => Response.json({ phone: '06 39 98 12 34' }));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });
    expect(screen.getByRole('heading', { name: 'Ramonage et nettoyage de toit' })).toBeInTheDocument();
    expect(screen.getByText(fr.company.name)).toBeInTheDocument();
    expect(screen.getByText('Annonay et alentours')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: fr.company.name })).not.toBeInTheDocument();
    expect(screen.queryByText(/06 39 98 12 34/)).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Mentions légales' })).toHaveAttribute('href', '/mentions-legales');
    expect(screen.getByRole('link', { name: 'Politique de confidentialité' })).toHaveAttribute(
      'href',
      '/confidentialite',
    );
    expect(screen.getByRole('link', { name: 'Mentions légales' })).not.toHaveAttribute('target');
    expect(document.body).toHaveFocus();
  });

  it('opens the panel of an appointment at its own address, and gives the focus back on return', async () => {
    const { router } = renderPage(() => Response.json({ phone: '06 39 98 12 34' }));

    await userEvent.click(appointment());

    expect(router.state.location.search).toBe('?pour=rendez-vous');
    expect(screen.getByRole('heading', { name: 'Prendre un rendez-vous' })).toHaveFocus();
    expect(await screen.findByRole('link', { name: /^Appeler/ })).toHaveAttribute('href', 'tel:0639981234');
    expect(screen.getByRole('link', { name: 'Accès administrateur' })).toBeInTheDocument();
    // In a new tab, so that what is typed in the panel stays.
    for (const name of ['Mentions légales', 'Politique de confidentialité']) {
      expect(screen.getByRole('link', { name })).toHaveAttribute('target', '_blank');
    }
    expect(screen.getByText('Annonay et alentours')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: 'Retour' }));
    expect(router.state.location.search).toBe('');
    expect(appointment()).toHaveFocus();
  });

  it('leads the customers to their sign-in while the customer accounts are open', async () => {
    renderPage(() => Response.json({}), { customerAccountOpen: true });

    await userEvent.click(await screen.findByRole('link', { name: 'Mon espace client' }));

    expect(screen.getByText('Connexion du client')).toBeInTheDocument();
  });

  it.each(['/', '/?pour=rendez-vous'])(
    'says nothing of the customer space at %s while the customer accounts are closed',
    async (url) => {
      const { fetchMock } = renderPage(() => Response.json({}), { url });

      await waitFor(() => {
        expect(fetchMock).toHaveBeenCalledTimes(2);
      });
      expect(screen.queryByRole('link', { name: /Mon espace client|Me connecter/ })).not.toBeInTheDocument();
    },
  );

  it.each<[string, ApiResponses[string]]>([
    ['no number is set', () => Response.json({})],
    ['the server fails', () => new Response(null, { status: 500 })],
    ['the server does not answer yet', noAnswer],
  ])('offers an appointment without a call when %s', async (_, company) => {
    const { fetchMock } = renderPage(company, { url: '/?pour=rendez-vous' });

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });
    expect(screen.getByRole('button', { name: /Être rappelé/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Appeler/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
