import { screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { HistoryPage } from './HistoryPage';
import type { ContactSync, ContactSyncOperation } from './useContactSync';

const notConnected: ContactSync = {
  account: 'ramonage@example.com',
  connected: false,
  operations: [],
};

const camilleUpdated: ContactSyncOperation = {
  id: 3,
  customerId: '11111111-1111-4111-8111-111111111111',
  customerName: 'Camille Durand',
  action: 'update',
  doneBy: 'admin@example.com',
  doneAt: new Date(2026, 11, 4, 10, 42).toISOString(),
};

const connected: ContactSync = {
  account: 'ramonage@example.com',
  connected: true,
  connectedBy: 'admin@example.com',
  connectedAt: '2026-12-01T09:00:00Z',
  operations: [
    camilleUpdated,
    {
      id: 2,
      customerId: '22222222-2222-4222-8222-222222222222',
      customerName: 'Élise Martin',
      action: 'create',
      failure: 'google-unavailable',
      doneBy: 'secretariat@example.com',
      doneAt: new Date(2026, 11, 3, 17, 5).toISOString(),
    },
  ],
};

function renderPage(sync: ContactSync | Response, url = '/historique') {
  stubApi({ 'GET /contact-sync': () => (sync instanceof Response ? sync : Response.json(sync)) });
  return renderRoutes([{ path: '/historique', element: <HistoryPage /> }], url);
}

describe('HistoryPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('says when no operation was sent yet, without any account or link to connect it', async () => {
    renderPage(notConnected);

    expect(await screen.findByText('Aucune opération pour le moment.')).toBeInTheDocument();
    expect(screen.queryByText('ramonage@example.com')).not.toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });

  it('shows the latest operations and their failures', async () => {
    renderPage(connected);

    const table = within(await screen.findByRole('region', { name: 'Dernières opérations' })).getByRole('table');
    const [, first, second] = within(table).getAllByRole('row');
    expect(first).toHaveTextContent('04/12 10:42');
    expect(first).toHaveTextContent('Camille Durand');
    expect(first).toHaveTextContent('Modification');
    expect(first).toHaveTextContent('Réussie');
    expect(second).toHaveTextContent('Élise MartinCréation');
    expect(second).toHaveTextContent('Échec');
    expect(second).not.toHaveTextContent('Google Contacts ne répond pas');
    expect(second).toHaveTextContent('secretariat@example.com');
  });

  it('marks each failure, without its reason', async () => {
    renderPage({
      ...connected,
      operations: (['not-connected', 'access-revoked', 'google-refused'] as const).map((failure, index) => ({
        ...camilleUpdated,
        id: index,
        failure,
      })),
    });

    const table = within(await screen.findByRole('region', { name: 'Dernières opérations' })).getByRole('table');
    expect(within(table).getByRole('columnheader', { name: 'Synchro' })).toBeInTheDocument();
    const [, ...rows] = within(table).getAllByRole('row');
    for (const row of rows) {
      expect(within(row).getAllByRole('cell')[3]).toHaveTextContent(/^Échec$/);
    }
  });

  it('tells which account to choose when another one was chosen at Google', async () => {
    renderPage(notConnected, '/historique?connexion=autre-compte&compte=camille%2Bperso%40example.com');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'camille+perso@example.com ne peut pas être relié : déconnectez-vous puis reconnectez-vous en choisissant ramonage@example.com.',
    );
  });

  it('does not show a text that is not an address', async () => {
    renderPage(notConnected, '/historique?connexion=autre-compte&compte=Appelez%20le%2006%2000%2000%2000%2000');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Un autre compte ne peut pas être relié : déconnectez-vous puis reconnectez-vous en choisissant ramonage@example.com.',
    );
  });

  it('tells when the connection failed', async () => {
    renderPage(notConnected, '/historique?connexion=echec');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'La connexion à Google Contacts a échoué : déconnectez-vous puis reconnectez-vous avec ramonage@example.com pour réessayer.',
    );
  });

  it('tells when the history could not be loaded', async () => {
    renderPage(new Response(null, { status: 500 }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "L'historique n'a pas pu être chargé. Rechargez la page.",
    );
  });
});
