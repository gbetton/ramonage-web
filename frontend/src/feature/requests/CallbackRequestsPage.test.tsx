import { screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { components } from '../../api/schema';
import { noAnswer, renderRoutes, stubApi } from '../../test/api';
import { CallbackRequestsPage } from './CallbackRequestsPage';

type ReceivedCallbackRequest = components['schemas']['ReceivedCallbackRequest'];

const both: ReceivedCallbackRequest = {
  id: '6f1c1f0e-0000-4000-8000-000000000001',
  services: ['chimney-sweeping', 'roof-cleaning'],
  lastName: 'Perrin',
  firstName: 'Marc',
  phone: '06 39 98 72 46',
  town: 'Rumilly',
  // Without a time zone: the time of the device, whatever the one of the tests.
  sentAt: '2026-12-22T08:05:00',
};
const roof: ReceivedCallbackRequest = {
  ...both,
  id: '6f1c1f0e-0000-4000-8000-000000000002',
  services: ['roof-cleaning'],
  lastName: 'Faure',
  firstName: 'Inès',
  phone: '+33 6 39 98 94 35',
  town: 'Thônes',
  sentAt: '2026-12-24T18:42:00',
};

function renderPage(answer: () => Response | Promise<Response>) {
  stubApi({ 'GET /callback-requests': answer });
  renderRoutes([{ path: '/demandes-de-rappel', element: <CallbackRequestsPage /> }], '/demandes-de-rappel');
}

describe('CallbackRequestsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the requests in the order given, with everything the visitor gave and the date', async () => {
    renderPage(() => Response.json([both, roof]));

    expect(await screen.findByRole('heading', { name: /^Demandes de rappel\s*2$/ })).toBeInTheDocument();
    const [, ...rows] = screen.getAllByRole('row');
    const cells = rows.map((row) =>
      within(row)
        .getAllByRole('cell')
        .map((cell) => cell.textContent),
    );
    expect(cells).toEqual([
      ['mar. 22 déc. 2026, 8 h 05', 'Perrin Marc', '06 39 98 72 46', 'Rumilly', 'RamonageNettoyage de toit'],
      ['jeu. 24 déc. 2026, 18 h 42', 'Faure Inès', '+33 6 39 98 94 35', 'Thônes', 'Nettoyage de toit'],
    ]);
  });

  it('calls the visitor from their number', async () => {
    renderPage(() => Response.json([both]));

    expect(await screen.findByRole('link', { name: '06 39 98 72 46' })).toHaveAttribute('href', 'tel:0639987246');
  });

  it('says that there is no request', async () => {
    renderPage(() => Response.json([]));

    expect(await screen.findByText('Aucune demande de rappel.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Demandes de rappel' })).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('says that the requests are loading', async () => {
    renderPage(noAnswer);

    expect(await screen.findByText('Chargement…')).toBeInTheDocument();
    expect(screen.queryByText('Aucune demande de rappel.')).not.toBeInTheDocument();
  });

  it('says when the requests cannot be loaded', async () => {
    renderPage(() => new Response(null, { status: 500 }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "Les demandes de rappel n'ont pas pu être chargées. Rechargez la page.",
    );
  });
});
