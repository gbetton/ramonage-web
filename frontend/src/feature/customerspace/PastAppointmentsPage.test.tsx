import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { RequireCustomerAccount } from '../auth/RequireCustomerAccount';
import { pastAppointments, spaceCustomer } from './customerSpaceFixtures';
import { CustomerSpacePage } from './CustomerSpacePage';
import { PastAppointmentsPage } from './PastAppointmentsPage';

const inSpace = (page: ReactNode) => <RequireCustomerAccount homePath="/">{page}</RequireCustomerAccount>;

function renderPage(responses: ApiResponses = {}, path = '/espace-client/rendez-vous-passes') {
  stubApi({
    'GET /session': () => Response.json({ signedInAs: 'customer', publicSiteOpen: true, customerAccountOpen: true }),
    'GET /customer-space/me': () => Response.json(spaceCustomer),
    'GET /customer-space/past-appointments': () => Response.json(pastAppointments),
    ...responses,
  });
  return renderRoutes(
    [
      { path: '/espace-client/rendez-vous-passes', element: inSpace(<PastAppointmentsPage />) },
      { path: '/espace-client', element: inSpace(<CustomerSpacePage />) },
      { path: '/espace-client/connexion', element: <p>Connexion</p> },
    ],
    path,
  );
}

describe('PastAppointmentsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the past appointments by year in France, the most recent first, and what each was for', async () => {
    renderPage();

    const years = await screen.findAllByRole('region');
    expect(years.map((year) => within(year).getByRole('heading').textContent)).toEqual(['2026', '2025']);
    expect(years.map((year) => year.textContent)).toEqual([
      '2026Mardi 13 janvier à 14\u00a0hRamonageJeudi 1 janvier à 0\u00a0h\u00a030Nettoyage de toit',
      '2025Jeudi 16 janvier à 10\u00a0hRamonageNettoyage de toit',
    ]);
  });

  it('is opened from the last appointment, and leads back to the space', async () => {
    renderPage({}, '/espace-client');

    await userEvent.click(await screen.findByRole('link', { name: 'Tous vos rendez-vous passés ›' }));
    expect(await screen.findByRole('heading', { name: 'Vos rendez-vous passés' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: '‹ Mon espace' }));
    expect(await screen.findByRole('heading', { name: 'Bonjour Camille Durand' })).toBeInTheDocument();
  });

  it('says that there is none', async () => {
    renderPage({ 'GET /customer-space/past-appointments': () => Response.json([]) });

    expect(await screen.findByText('Aucun rendez-vous passé.')).toBeInTheDocument();
    expect(screen.queryByRole('list')).not.toBeInTheDocument();
  });

  it('says that they could not be loaded, and tries again', async () => {
    let fails = true;
    renderPage({
      'GET /customer-space/past-appointments': () =>
        fails ? new Response(null, { status: 500 }) : Response.json(pastAppointments),
    });

    expect(await screen.findByRole('alert')).toHaveTextContent("Vos rendez-vous passés n'ont pas pu être chargés.");
    fails = false;
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByRole('region', { name: '2026' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('leads to the sign-in when the session has ended', async () => {
    let signedInAs = 'customer';
    renderPage({
      'GET /session': () => Response.json({ signedInAs, publicSiteOpen: true, customerAccountOpen: true }),
      'GET /customer-space/past-appointments': () => {
        signedInAs = 'nobody';
        return new Response(null, { status: 401 });
      },
    });

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });
});
