import { screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { HistoryPage } from './HistoryPage';
import type { ContactSync, ContactSyncOperation } from './useContactSync';

const notConnected: ContactSync = {
  account: 'ramonage@example.com',
  connected: false,
  operations: [],
  failingCustomers: [],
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
  failingCustomers: ['Élise Martin'],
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

  it('offers to connect the account of the instance', async () => {
    renderPage(notConnected);

    expect(await screen.findByText('Non connecté')).toBeInTheDocument();
    expect(screen.getByText('ramonage@example.com')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Connecter' })).toHaveAttribute('href', '/oauth2/google-contacts');
    expect(screen.getByText('Aucune pour le moment')).toBeInTheDocument();
    expect(screen.getByText('0 fiche')).toBeInTheDocument();
    expect(screen.getByText('Aucune opération pour le moment.')).toBeInTheDocument();
  });

  it('shows the latest operations, the last result and the customers to check', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 4, 18, 0));
    renderPage(connected);

    expect(await screen.findByText('Connecté')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Reconnecter' })).toHaveAttribute('href', '/oauth2/google-contacts');
    expect(screen.getByText("Aujourd'hui à 10:42")).toBeInTheDocument();
    expect(screen.getByText('1 fiche')).toBeInTheDocument();
    expect(screen.getByText('Élise Martin à vérifier')).toBeInTheDocument();

    const table = within(screen.getByRole('region', { name: 'Dernières opérations' })).getByRole('table');
    const [, first, second] = within(table).getAllByRole('row');
    expect(first).toHaveTextContent('04/12 10:42');
    expect(first).toHaveTextContent('Camille Durand');
    expect(first).toHaveTextContent('Modification');
    expect(first).toHaveTextContent('Réussie');
    expect(second).toHaveTextContent('Élise MartinCréation');
    expect(second).toHaveTextContent(
      'ÉchecGoogle Contacts ne répond pas : la fiche partira à sa prochaine modification.',
    );
    expect(second).toHaveTextContent('secretariat@example.com');
  });

  it('names how many other customers are to check, and a failed last operation', async () => {
    renderPage({
      ...connected,
      operations: connected.operations.slice(1),
      failingCustomers: ['Élise Martin', 'Paul Lefèvre', 'Camille Durand'],
    });

    expect(await screen.findByText('3 fiches')).toBeInTheDocument();
    expect(screen.getByText('Élise Martin et 2 autres à vérifier')).toBeInTheDocument();
    expect(screen.getByText('Le 03/12 à 17:05')).toBeInTheDocument();
  });

  it('explains each failure', async () => {
    const reasons = {
      'not-connected': 'Compte Google non connecté.',
      'access-revoked': 'Accès au compte Google retiré : reconnectez-le.',
      'google-refused': 'Google Contacts a refusé la fiche.',
    } as const;
    renderPage({
      ...connected,
      operations: Object.keys(reasons).map((failure, index) => ({
        ...camilleUpdated,
        id: index,
        failure: failure as keyof typeof reasons,
      })),
    });

    for (const text of Object.values(reasons)) {
      expect(await screen.findByText(text)).toBeInTheDocument();
    }
  });

  it('tells which account to choose when another one was chosen at Google', async () => {
    renderPage(notConnected, '/historique?connexion=autre-compte&compte=camille%2Bperso%40example.com');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Choisissez le compte ramonage@example.com : camille+perso@example.com ne peut pas être connecté.',
    );
  });

  it('does not show a text that is not an address', async () => {
    renderPage(notConnected, '/historique?connexion=autre-compte&compte=Appelez%20le%2006%2000%2000%2000%2000');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Choisissez le compte ramonage@example.com : un autre compte ne peut pas être connecté.',
    );
  });

  it('tells when the connection failed', async () => {
    renderPage(notConnected, '/historique?connexion=echec');

    expect(await screen.findByRole('alert')).toHaveTextContent('La connexion au compte Google a échoué. Réessayez.');
  });

  it('tells when the history could not be loaded', async () => {
    renderPage(new Response(null, { status: 500 }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "L'historique n'a pas pu être chargé. Rechargez la page.",
    );
  });
});
