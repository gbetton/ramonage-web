import { screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import type { ContactSync } from '../contacts/useContactSync';
import { HistoryPage } from './HistoryPage';
import type { HistoryEntry } from './useHistory';

const account: ContactSync = { account: 'ramonage@example.com', connected: true };

const moved: HistoryEntry = {
  id: 'change-4',
  subject: 'appointment',
  customerName: 'Camille Durand',
  action: 'update',
  changedFields: ['startsAt'],
  startsAt: new Date(2026, 11, 11, 14).toISOString(),
  durationMinutes: 60,
  previousStartsAt: new Date(2026, 11, 10, 9).toISOString(),
  previousDurationMinutes: 60,
  doneBy: 'admin@example.com',
  doneAt: new Date(2026, 11, 14, 9, 42).toISOString(),
};

const edited: HistoryEntry = {
  id: 'change-3',
  subject: 'customer',
  customerName: 'Élise Martin',
  action: 'update',
  changedFields: ['phone', 'address'],
  sync: 'succeeded',
  doneBy: 'secretariat@example.com',
  doneAt: new Date(2026, 11, 14, 9, 30).toISOString(),
};

const booked: HistoryEntry = {
  id: 'change-2',
  subject: 'appointment',
  customerName: 'Hugo Roux',
  action: 'create',
  changedFields: [],
  startsAt: new Date(2026, 11, 15, 10).toISOString(),
  durationMinutes: 60,
  doneBy: 'admin@example.com',
  doneAt: new Date(2026, 11, 13, 17, 5).toISOString(),
};

const failed: HistoryEntry = {
  id: 'sync-1',
  subject: 'customer',
  customerName: 'Jules Petit',
  action: 'create',
  changedFields: [],
  sync: 'failed',
  doneBy: 'admin@example.com',
  doneAt: new Date(2026, 11, 13, 16, 20).toISOString(),
};

function renderPage(history: HistoryEntry[] | Response, url = '/historique') {
  stubApi({
    'GET /contact-sync': () => Response.json(account),
    'GET /history': () => (history instanceof Response ? history : Response.json(history)),
  });
  return renderRoutes([{ path: '/historique', element: <HistoryPage /> }], url);
}

async function rows() {
  const table = within(await screen.findByRole('region', { name: 'Dernières opérations' })).getByRole('table');
  return within(table)
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole('cell')
        // The times do not break across lines: read their spaces as such.
        .map((cell) => cell.textContent.replaceAll('\u00a0', ' ')),
    );
}

describe('HistoryPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('says when nothing was changed yet, without any account or link to connect it', async () => {
    renderPage([]);

    expect(await screen.findByText('Aucune opération pour le moment.')).toBeInTheDocument();
    expect(screen.queryByText('ramonage@example.com')).not.toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });

  it('shows each change with its customer, its detail and its synchronization in their own columns', async () => {
    renderPage([moved, edited, booked, failed]);

    const table = await rows();
    expect(screen.getAllByRole('columnheader').map((header) => header.textContent)).toEqual([
      'Date',
      'Type',
      'Client',
      'Action',
      'Détail',
      'Synchro',
      'Par',
    ]);
    expect(table).toEqual([
      [
        '14/12 09:42',
        'Rendez-vous',
        'Camille Durand',
        'Déplacé',
        'jeu. 10 déc. 9 h → ven. 11 déc. 14 h',
        '—',
        'admin@example.com',
      ],
      [
        '14/12 09:30',
        'Client',
        'Élise Martin',
        'Modification',
        'téléphone, adresse',
        'Réussie',
        'secretariat@example.com',
      ],
      ['13/12 17:05', 'Rendez-vous', 'Hugo Roux', 'Création', 'mar. 15 déc. 10 h – 11 h', '—', 'admin@example.com'],
      ['13/12 16:20', 'Client', 'Jules Petit', 'Création', '—', 'Échec', 'admin@example.com'],
    ]);
  });

  it('tells the fields of an appointment changed without a move', async () => {
    renderPage([{ ...booked, action: 'update', changedFields: ['customer', 'durationMinutes', 'notes'] }]);

    expect((await rows())[0]?.slice(3, 5)).toEqual(['Modification', 'client, durée, notes']);
  });

  it('tells the other fields changed with a move', async () => {
    renderPage([{ ...moved, changedFields: ['startsAt', 'notes'] }]);

    expect((await rows())[0]?.[4]).toBe('jeu. 10 déc. 9 h → ven. 11 déc. 14 h · notes');
  });

  it('tells which account to choose when another one was chosen at Google', async () => {
    renderPage([], '/historique?connexion=autre-compte&compte=camille%2Bperso%40example.com');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'camille+perso@example.com ne peut pas être relié : déconnectez-vous puis reconnectez-vous en choisissant ramonage@example.com.',
    );
  });

  it('does not show a text that is not an address', async () => {
    renderPage([], '/historique?connexion=autre-compte&compte=Appelez%20le%2006%2000%2000%2000%2000');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Un autre compte ne peut pas être relié : déconnectez-vous puis reconnectez-vous en choisissant ramonage@example.com.',
    );
  });

  it('tells when the connection failed', async () => {
    renderPage([], '/historique?connexion=echec');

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
