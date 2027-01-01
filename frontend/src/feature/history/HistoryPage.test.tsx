import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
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
        .map((cell) => cell.textContent.replaceAll('\u00a0', ' ').replaceAll('\u2060', '')),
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

  it('sends again an appointment that failed, and only an appointment', async () => {
    const user = userEvent.setup();
    let retrying = false;
    const unsent: HistoryEntry = { ...booked, sync: 'failed', appointmentId: 'a-1' };
    stubApi({
      'GET /contact-sync': () => Response.json(account),
      'GET /history': () => Response.json([retrying ? { ...unsent, retrying } : unsent, failed]),
      'POST /appointments/a-1/calendar-sync': () => {
        retrying = true;
        return new Response(null, { status: 202 });
      },
    });
    renderRoutes([{ path: '/historique', element: <HistoryPage /> }], '/historique');

    // The line of the customer has none.
    const button = await screen.findByRole('button', { name: 'Réessayer' });
    expect(button).toBeEnabled();
    await user.click(button);

    await waitFor(() => {
      expect(retrying).toBe(true);
      expect(screen.getByRole('button', { name: 'Réessayer' })).toBeDisabled();
    });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('tells when an appointment could not be asked to go again', async () => {
    const user = userEvent.setup();
    stubApi({
      'GET /contact-sync': () => Response.json(account),
      'GET /history': () => Response.json([{ ...booked, sync: 'failed', appointmentId: 'a-1' }]),
      'POST /appointments/a-1/calendar-sync': () => new Response(null, { status: 500 }),
    });
    renderRoutes([{ path: '/historique', element: <HistoryPage /> }], '/historique');

    await user.click(await screen.findByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('La demande a échoué. Réessayez.');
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
      'La connexion à Google a échoué : déconnectez-vous puis reconnectez-vous avec ramonage@example.com pour réessayer.',
    );
  });

  it('tells when the history could not be loaded', async () => {
    renderPage(new Response(null, { status: 500 }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "L'historique n'a pas pu être chargé. Rechargez la page.",
    );
  });
});

describe('HistoryPage filters', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  /** A back end that keeps the entries whose customer contains the `customer` filter, and tells the queries. */
  function renderFiltered() {
    const fetchMock = stubApi({
      'GET /contact-sync': () => Response.json(account),
      'GET /history': (request) => {
        const customer = new URL(request.url).searchParams.get('customer') ?? '';
        return Response.json([moved, edited, booked, failed].filter((entry) => entry.customerName.includes(customer)));
      },
      'GET /history/suggestions': () =>
        Response.json({
          customers: ['Camille Durand', 'Élise Martin'],
          customersDeleted: false,
          admins: ['admin@example.com'],
        }),
    });
    renderRoutes([{ path: '/historique', element: <HistoryPage /> }], '/historique');
    const queries = () =>
      fetchMock.mock.calls
        .map(([request]) => new URL(request.url))
        .filter((url) => url.pathname === '/api/history')
        .map((url) => url.search);
    return { queries };
  }

  it('says that a customer changed their own record, and finds these changes', async () => {
    const user = userEvent.setup();
    const byCustomer: HistoryEntry = { ...edited, doneBy: 'customer' };
    const asked: (string | null)[] = [];
    stubApi({
      'GET /contact-sync': () => Response.json(account),
      'GET /history': (request) => {
        asked.push(new URL(request.url).searchParams.get('by'));
        return Response.json([byCustomer]);
      },
      'GET /history/suggestions': () =>
        Response.json({ customers: [], customersDeleted: false, admins: ['leon@example.com', 'customer'] }),
    });
    renderRoutes([{ path: '/historique', element: <HistoryPage /> }], '/historique');

    expect((await rows())[0]?.at(-1)).toBe('Client');
    await user.click(screen.getByRole('button', { name: 'Filtres' }));
    await waitFor(() => {
      expect(document.querySelector('#history-admins option:last-child')).toHaveValue('Client');
    });
    const filter = screen.getByLabelText('Filtrer par auteur');
    await user.type(filter, 'client');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('customer');
    });

    // A part of it is enough, unless it is also in the address of an administrator.
    await user.clear(filter);
    await user.type(filter, 'le');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('le');
    });
    await user.clear(filter);
    await user.type(filter, 'cli');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('customer');
    });
  });

  it('says that the app deleted a customer by itself, and finds these changes', async () => {
    const user = userEvent.setup();
    const asked: (string | null)[] = [];
    stubApi({
      'GET /contact-sync': () => Response.json(account),
      'GET /history': (request) => {
        asked.push(new URL(request.url).searchParams.get('by'));
        return Response.json([{ ...edited, action: 'delete', changedFields: [], doneBy: 'automatic' }]);
      },
      'GET /history/suggestions': () =>
        Response.json({ customers: [], customersDeleted: true, admins: ['leon@example.com', 'automatic'] }),
    });
    renderRoutes([{ path: '/historique', element: <HistoryPage /> }], '/historique');

    expect((await rows())[0]?.at(-1)).toBe('Automatique');
    await user.click(screen.getByRole('button', { name: 'Filtres' }));
    await user.type(screen.getByLabelText('Filtrer par auteur'), 'automatique');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('automatic');
    });
  });

  it('says that a customer is deleted, without their name, and finds the changes of the deleted ones', async () => {
    const user = userEvent.setup();
    const deleted: HistoryEntry = { ...edited, customerName: '', customerDeleted: true };
    const unknown: HistoryEntry = { ...booked, customerName: '' };
    const asked: string[] = [];
    stubApi({
      'GET /contact-sync': () => Response.json(account),
      'GET /history': (request) => {
        asked.push(new URL(request.url).search);
        return Response.json([deleted, unknown]);
      },
      'GET /history/suggestions': () =>
        Response.json({ customers: ['Clio Martin'], customersDeleted: true, admins: [] }),
    });
    renderRoutes([{ path: '/historique', element: <HistoryPage /> }], '/historique');

    expect((await rows()).map((cells) => cells[2])).toEqual(['Client supprimé', '—']);
    await user.click(screen.getByRole('button', { name: 'Filtres' }));
    await waitFor(() => {
      expect(document.querySelector('#history-customers option:last-child')).toHaveValue('Client supprimé');
    });
    const filter = screen.getByLabelText('Filtrer par client');
    await user.type(filter, 'client supprimé');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('?customerDeleted=true');
    });

    // A part of it is enough, unless it is also in the name of a customer.
    await user.clear(filter);
    await user.type(filter, 'cli');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('?customer=cli');
    });
    await user.type(filter, 'ent');
    await waitFor(() => {
      expect(asked.at(-1)).toBe('?customerDeleted=true');
    });
  });

  it('hides the filters at first, behind a button', async () => {
    renderFiltered();

    const toggle = await screen.findByRole('button', { name: 'Filtres' });
    expect(toggle).toHaveAttribute('aria-pressed', 'false');
    expect(screen.queryByRole('combobox', { name: 'Filtrer par type' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Du')).not.toBeInTheDocument();
  });

  it('shows a filter under each column header but Détail', async () => {
    const user = userEvent.setup();
    renderFiltered();

    await user.click(await screen.findByRole('button', { name: 'Filtres' }));

    expect(screen.getByRole('button', { name: 'Filtres' })).toHaveAttribute('aria-pressed', 'true');
    const header = (index: number) => {
      const found = screen.getAllByRole('columnheader')[index];
      if (found === undefined) throw new Error(`No column ${String(index)}`);
      return found;
    };
    expect(within(header(0)).getByLabelText('Du')).toHaveAttribute('type', 'date');
    expect(within(header(0)).getByLabelText('Au')).toHaveAttribute('type', 'date');
    expect(within(header(1)).getByRole('combobox', { name: 'Filtrer par type' })).toBeInTheDocument();
    expect(within(header(2)).getByRole('combobox', { name: 'Filtrer par client' })).toBeInTheDocument();
    expect(
      within(header(3))
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Toutes', 'Création', 'Modification', 'Déplacé', 'Suppression']);
    expect(within(header(4)).queryByRole('textbox')).not.toBeInTheDocument();
    expect(within(header(4)).queryByRole('combobox')).not.toBeInTheDocument();
    expect(
      within(header(5))
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Toutes', 'Réussie', 'Échec', 'Non envoyé']);
    expect(within(header(6)).getByRole('combobox', { name: 'Filtrer par auteur' })).toBeInTheDocument();
  });

  it('suggests the customers and the administrators of the history', async () => {
    const user = userEvent.setup();
    renderFiltered();

    await user.click(await screen.findByRole('button', { name: 'Filtres' }));

    const customers = screen.getByRole('combobox', { name: 'Filtrer par client' });
    await waitFor(() => {
      expect(
        [...((customers as HTMLInputElement).list?.querySelectorAll('option') ?? [])].map((option) => option.value),
      ).toEqual(['Camille Durand', 'Élise Martin']);
    });
  });

  it('asks the back end for the filters chosen, and tells when nothing matches', async () => {
    const user = userEvent.setup();
    const { queries } = renderFiltered();
    await user.click(await screen.findByRole('button', { name: 'Filtres' }));

    await user.selectOptions(screen.getByRole('combobox', { name: 'Filtrer par action' }), 'Déplacé');
    await user.type(screen.getByLabelText('Du'), '2026-12-01');
    await user.type(screen.getByRole('combobox', { name: 'Filtrer par client' }), 'Nobody');

    expect(await screen.findByText('Aucune opération ne correspond aux filtres.')).toBeInTheDocument();
    expect(queries().at(-1)).toBe('?from=2026-12-01&customer=Nobody&action=move');
  });

  it('clears the filters when they are hidden', async () => {
    const user = userEvent.setup();
    const { queries } = renderFiltered();
    await user.click(await screen.findByRole('button', { name: 'Filtres' }));
    await user.type(screen.getByRole('combobox', { name: 'Filtrer par client' }), 'Nobody');
    await screen.findByText('Aucune opération ne correspond aux filtres.');

    await user.click(screen.getByRole('button', { name: 'Filtres' }));

    expect(await screen.findByText('Jules Petit')).toBeInTheDocument();
    // The list already known shows first, then it is asked again.
    await waitFor(() => {
      expect(queries().at(-1)).toBe('');
    });
  });
});
