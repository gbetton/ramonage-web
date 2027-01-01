import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubApi, type ApiResponses } from '../../test/api';
import { customerReads, renderCustomersPage as renderPage } from './testing';
import type { NextAppointment } from '../appointment/useAppointments';
import type { Customer } from './useCustomers';
import { camille } from './customerFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';

const paul: Customer = {
  id: '22222222-2222-4222-8222-222222222222',
  firstName: 'Paul',
  lastName: 'Lefèvre',
  phone: '04 50 11 22 33',
  address: '3 Chemin du Lac 74600 Seynod',
  // Added before the appliances were recorded.
  inserts: [],
  fluePipe: false,
  heatingSystems: [],
  createdAt: '2026-12-02T09:00:00Z',
  updatedAt: '2026-12-02T09:00:00Z',
};

/** A back end with the given customers, ten a page, searched as the front end did; the list follows the deletions. */
function stubCustomers(initial: Customer[], overrides: ApiResponses = {}, next: NextAppointment[] = []) {
  let customers = initial;
  return stubApi({
    ...customerReads(() => customers, initial, next),
    'GET /working-hours': () => Response.json(defaultWorkingHours),
    [`DELETE /customers/${camille.id}`]: () => {
      customers = customers.filter((customer) => customer.id !== camille.id);
      return new Response(null, { status: 204 });
    },
    ...overrides,
  });
}

/**
 * A back end that saves the appointments of [customer], on Tuesday 8 December 2026: the calendar opens on that month.
 * Only the date is faked, so that the timers still run.
 */
function stubScheduling(customer: Customer) {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-12-08T09:00:00Z'));
  stubCustomers([camille, paul], {
    'POST /appointments': async (request) => {
      const details = (await request.clone().json()) as { startsAt: string; durationMinutes: number };
      return Response.json({ id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc', customer, ...details }, { status: 201 });
    },
  });
}

/** Checks the customer chosen in the open appointment form, saves it on Thursday 10 at 9 h, then waits for the agenda. */
async function saveAtNine(customer: string, router: ReturnType<typeof renderPage>) {
  const dialog = screen.getByRole('dialog', { name: 'Nouveau rendez-vous' });
  expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveValue(customer);
  await userEvent.click(within(dialog).getByRole('button', { name: /^jeudi 10 décembre 2026/ }));
  await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Début *' }), '09:00');
  await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));
  await vi.waitFor(() => {
    expect(router.state.location.pathname).toBe('/rendez-vous');
  });
}

describe('CustomersPage', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('shows that the customers are being loaded, not that there are none', async () => {
    let answer: (response: Response) => void = () => undefined;
    stubCustomers([], { 'GET /customers/page': () => new Promise((resolve) => (answer = resolve)) });
    renderPage();

    expect(await screen.findByTestId('customers-loading')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
    expect(screen.queryByText(/Aucun client/)).not.toBeInTheDocument();

    answer(Response.json({ customers: [], nextAppointments: [], total: 0, pageSize: 10, sharedEmailCount: 0 }));
    expect(await screen.findByText(/Aucun client/)).toBeInTheDocument();
    expect(screen.queryByTestId('customers-loading')).not.toBeInTheDocument();
    expect(screen.getByRole('status')).toBeEmptyDOMElement();
  });

  it('lists the customers, without details until one is selected', async () => {
    stubCustomers([camille, paul]);
    renderPage();

    expect(screen.getByRole('heading', { name: /^Clients/ })).toBeInTheDocument();
    await screen.findByText('Durand Camille');
    const rows = screen.getAllByRole('row');
    expect(rows).toHaveLength(3);
    expect(rows[1]).toHaveTextContent('Durand Camille');
    expect(rows[1]).toHaveTextContent('06 12 34 56 78');
    expect(rows[1]).toHaveTextContent('12 Rue des Lilas 74000 Annecy');
    expect(rows[2]).toHaveTextContent('Lefèvre Paul');
    expect(screen.getByRole('heading', { name: /^Clients/ })).toHaveTextContent('2');
    expect(screen.queryByRole('region')).not.toBeInTheDocument();
  });

  it('shows the insert types and the next appointment of each customer, which opens the agenda on it', async () => {
    stubCustomers([camille, paul], {}, [
      {
        customerId: camille.id,
        appointment: { id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', startsAt: '2026-12-10T08:00:00Z' },
      },
    ]);
    const router = renderPage();

    const next = await screen.findByRole('link', { name: 'jeu. 10 déc. 2026, 9 h' });
    const [, camilleRow, paulRow] = screen.getAllByRole('row');
    expect(camilleRow).toContainElement(next);
    expect(camilleRow).toHaveTextContent('BoisGaz');
    // Added before the appliances were recorded, and nothing scheduled.
    expect(paulRow).toHaveTextContent('—');
    expect(paulRow).toHaveTextContent('Aucun');

    await userEvent.click(next);
    expect(router.state.location.pathname).toBe('/rendez-vous');
    expect(router.state.location.search).toBe('?semaine=2026-12-07&rdv=aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');
  });

  it('shows the details of the customer clicked, and keeps them in the address', async () => {
    stubCustomers([camille, paul]);
    const router = renderPage();

    await userEvent.click(await screen.findByText('06 12 34 56 78'));

    const details = screen.getByRole('region', { name: 'Camille Durand' });
    expect(details).toHaveTextContent('camille.durand@example.com');
    expect(details).toHaveTextContent('12 Rue des Lilas 74000 Annecy');
    expect(details).toHaveTextContent('Accès par le portail arrière.');
    expect(within(details).getByRole('heading', { name: 'Appareils' })).toBeInTheDocument();
    // The insert types, then the heating systems.
    expect(
      within(details)
        .getAllByRole('list')
        .map((list) =>
          within(list)
            .getAllByRole('listitem')
            .map((tag) => tag.textContent),
        ),
    ).toEqual([
      ['Bois', 'Gaz'],
      ['Poêle à bois', 'Insert'],
    ]);
    expect(details).toHaveTextContent('Tuyau de raccordement : Oui');
    expect(router.state.location.pathname).toBe(`/clients/${camille.id}`);
    expect(screen.getByRole('link', { name: 'Durand Camille' })).toHaveAttribute('aria-current', 'page');
  });

  it('closes the details with the button beside the name', async () => {
    stubCustomers([camille, paul]);
    const router = renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Fermer la fiche de Camille Durand' }));

    expect(router.state.location.pathname).toBe('/clients');
    expect(screen.queryByRole('region')).not.toBeInTheDocument();
    expect(screen.getByText('Durand Camille')).toBeInTheDocument();
  });

  it('opens a customer from the address, as after a reload', async () => {
    stubCustomers([camille, paul]);
    renderPage(`/clients/${paul.id}`);

    const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    expect(details).toHaveTextContent('—');
    expect(details).not.toHaveTextContent('Notes');
    // Nothing recorded yet about its appliances.
    expect(within(details).queryByRole('list')).not.toBeInTheDocument();
    expect(details).toHaveTextContent('Tuyau de raccordement : Non');
  });

  it('searches by name, phone or town, once the typing pauses', async () => {
    const fetchMock = stubCustomers([camille, paul]);
    renderPage();
    const search = await screen.findByRole('searchbox', { name: 'Rechercher un client' });
    await screen.findByText('Durand Camille');

    await userEvent.type(search, 'seynod');
    await vi.waitFor(() => {
      expect(screen.queryByText('Durand Camille')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Lefèvre Paul')).toBeInTheDocument();
    // One search for the whole word, not one a key.
    const searches = fetchMock.mock.calls.filter(([request]) => new URL(request.url).searchParams.has('search'));
    expect(searches.map(([request]) => new URL(request.url).searchParams.get('search'))).toEqual(['seynod']);

    await userEvent.clear(search);
    await userEvent.type(search, '0612');
    expect(await screen.findByText('Durand Camille')).toBeInTheDocument();
    expect(screen.queryByText('Lefèvre Paul')).not.toBeInTheDocument();

    await userEvent.clear(search);
    await userEvent.type(search, 'dupont');
    expect(await screen.findByText('Aucun client ne correspond à « dupont ».')).toBeInTheDocument();
  });

  it('shows ten customers a page, and moves from page to page in the header', async () => {
    const many = Array.from({ length: 12 }, (_, index) => ({
      ...paul,
      id: `33333333-3333-4333-8333-3333333333${String(index).padStart(2, '0')}`,
      lastName: `Client${String(index).padStart(2, '0')}`,
    }));
    stubCustomers(many);
    renderPage();

    await screen.findByText('Client00 Paul');
    const pages = screen.getByRole('navigation', { name: 'Pages des clients' });
    expect(pages).toHaveTextContent('Page 1 sur 2');
    expect(screen.getAllByRole('row')).toHaveLength(11);
    expect(screen.getByRole('heading', { name: /^Clients/ })).toHaveTextContent('12');
    expect(within(pages).getByRole('button', { name: 'Page précédente' })).toBeDisabled();

    await userEvent.click(within(pages).getByRole('button', { name: 'Page suivante' }));
    expect(await screen.findByText('Client10 Paul')).toBeInTheDocument();
    expect(screen.queryByText('Client00 Paul')).not.toBeInTheDocument();
    expect(pages).toHaveTextContent('Page 2 sur 2');
    expect(within(pages).getByRole('button', { name: 'Page suivante' })).toBeDisabled();

    // A new search starts again from the first page of what it finds.
    await userEvent.type(screen.getByRole('searchbox', { name: 'Rechercher un client' }), 'client0');
    await vi.waitFor(() => {
      expect(pages).toHaveTextContent('Page 1 sur 1');
    });
    expect(screen.getByText('Client00 Paul')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /^Clients/ })).toHaveTextContent('10');
  });

  it('shows the customers who share an e-mail address, until one of them is corrected', async () => {
    const email = 'camille.durand@example.com';
    const hugo: Customer = { ...paul, id: '44444444-4444-4444-8444-444444444444', lastName: 'Arnaud', email };
    let customers: Customer[] = [camille, paul, hugo];
    stubApi({
      ...customerReads(() => customers, [camille, paul, hugo]),
      [`PUT /customers/${hugo.id}`]: async (request) => {
        const corrected = { ...hugo, ...((await request.clone().json()) as Partial<Customer>) };
        customers = [camille, paul, corrected];
        return Response.json(corrected);
      },
    });
    renderPage();

    const notice = await screen.findByText('2 clients partagent une adresse e-mail.');
    expect(screen.getByText('Lefèvre Paul')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Afficher ces clients' }));
    await waitFor(() => {
      expect(screen.queryByText('Lefèvre Paul')).not.toBeInTheDocument();
    });
    expect(screen.getAllByRole('row')).toHaveLength(3);

    await userEvent.click(screen.getByRole('button', { name: 'Afficher tous les clients' }));
    expect(await screen.findByText('Lefèvre Paul')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Afficher ces clients' }));
    await userEvent.click(screen.getByText('Arnaud Paul'));
    await userEvent.click(await screen.findByRole('button', { name: 'Modifier' }));
    const field = within(screen.getByRole('dialog')).getByLabelText('E-mail');
    await userEvent.clear(field);
    await userEvent.type(field, 'hugo@example.com');
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    // Nothing to correct any more: the whole list is back.
    expect(await screen.findByText('Lefèvre Paul')).toBeInTheDocument();
    expect(notice).not.toBeInTheDocument();
  });

  it('opens from the address a customer that is not on the page shown', async () => {
    const many = Array.from({ length: 10 }, (_, index) => ({
      ...camille,
      id: `44444444-4444-4444-8444-4444444444${String(index).padStart(2, '0')}`,
      lastName: `Client${String(index).padStart(2, '0')}`,
    }));
    stubCustomers([...many, paul]);
    renderPage(`/clients/${paul.id}`);

    expect(await screen.findByRole('region', { name: 'Paul Lefèvre' })).toBeInTheDocument();
    expect(screen.queryByText('Lefèvre Paul')).not.toBeInTheDocument();
  });

  it('tells when there is no customer yet', async () => {
    stubCustomers([]);
    renderPage();

    expect(await screen.findByText('Aucun client pour le moment.')).toBeInTheDocument();
  });

  it('tells when the list could not be loaded', async () => {
    stubApi({ 'GET /customers/page': () => new Response(null, { status: 500 }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent("La liste des clients n'a pas pu être chargée.");
  });

  it('shows the next and the most recent appointment of the customer, as links to the agenda', async () => {
    stubCustomers([camille, paul], {
      [`GET /customers/${camille.id}/appointment-dates`]: () =>
        Response.json({
          next: { id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', startsAt: '2026-12-10T08:00:00Z' },
          last: { id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', startsAt: '2025-11-03T13:00:00Z' },
        }),
      [`GET /customers/${paul.id}/appointment-dates`]: () => Response.json({}),
    });
    const router = renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    const next = await within(details).findByRole('link', { name: 'jeu. 10 déc. 2026, 9 h' });
    expect(next.closest('div')).toHaveTextContent('Prochain rendez-vous');
    const last = within(details).getByRole('link', { name: 'lun. 3 nov. 2025, 14 h' });
    expect(last.closest('div')).toHaveTextContent('Dernier rendez-vous');

    await userEvent.click(screen.getByText('Lefèvre Paul'));
    const paulDetails = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    await vi.waitFor(() => {
      expect(within(paulDetails).getAllByText('Aucun')).toHaveLength(2);
    });

    await userEvent.click(screen.getByText('Durand Camille'));
    await userEvent.click(await screen.findByRole('link', { name: 'jeu. 10 déc. 2026, 9 h' }));
    expect(router.state.location.pathname).toBe('/rendez-vous');
    expect(router.state.location.search).toBe('?semaine=2026-12-07&rdv=aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');
  });

  it('opens the history of the appointments of the customer, from the bottom of the details', async () => {
    stubCustomers([camille, paul]);
    const router = renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    const history = within(details).getByRole('link', { name: 'Historique des rendez-vous' });
    expect(details.lastElementChild).toBe(history);
    await userEvent.click(history);

    expect(router.state.location.pathname).toBe(`/clients/${camille.id}/rendez-vous`);
  });

  it('schedules an appointment for the customer shown, then opens it in the agenda', async () => {
    stubScheduling(camille);
    const router = renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    // The actions are above the name.
    expect(
      within(details)
        .getByRole('button', { name: 'Planifier' })
        .compareDocumentPosition(within(details).getByRole('heading', { name: 'Camille Durand' })),
    ).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    await userEvent.click(within(details).getByRole('button', { name: 'Planifier' }));
    await saveAtNine('Durand Camille - Annecy', router);

    expect(router.state.location.search).toBe('?semaine=2026-12-07&rdv=cccccccc-cccc-4ccc-8ccc-cccccccccccc');
  });

  it('schedules an appointment from a customer row, without opening its details', async () => {
    stubScheduling(paul);
    const router = renderPage();

    await screen.findByText('Lefèvre Paul');
    const camilleRow = screen.getByRole('row', { name: /Durand Camille/ });
    const paulRow = screen.getByRole('row', { name: /Lefèvre Paul/ });
    expect(
      within(camilleRow).getByRole('button', { name: 'Planifier un rendez-vous pour Camille Durand' }),
    ).toBeInTheDocument();
    await userEvent.click(within(paulRow).getByRole('button', { name: 'Planifier un rendez-vous pour Paul Lefèvre' }));

    expect(router.state.location.pathname).toBe('/clients');
    expect(screen.queryByRole('region')).not.toBeInTheDocument();
    await saveAtNine('Lefèvre Paul - Seynod', router);
  });

  it('closes the appointment form without scheduling', async () => {
    stubCustomers([camille]);
    renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Planifier' }));
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('deletes a customer after confirmation', async () => {
    const fetchMock = stubCustomers([camille, paul]);
    const router = renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));
    const dialog = screen.getByRole('dialog', { name: 'Supprimer ce client ?' });
    expect(dialog).toHaveTextContent(
      'La fiche de Camille Durand, son compte, ses rendez-vous et ses demandes sont supprimés immédiatement',
    );
    expect(dialog).not.toHaveTextContent('sera annulé');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    expect(await screen.findByText('Lefèvre Paul')).toBeInTheDocument();
    await vi.waitFor(() => {
      expect(screen.queryByText('Durand Camille')).not.toBeInTheDocument();
    });
    expect(router.state.location.pathname).toBe('/clients');
    expect(screen.queryByRole('region')).not.toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([request]) => request.method)).toContain('DELETE');
  });

  it('warns that the planned appointment of a deleted customer is cancelled without telling them', async () => {
    stubCustomers([camille], {
      [`GET /customers/${camille.id}/appointment-dates`]: () =>
        Response.json({ planned: { id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc', startsAt: '2027-01-14T08:00:00Z' } }),
    });
    renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));

    expect(
      await screen.findByText(
        'Son rendez-vous du jeudi 14 janvier 2027 à 9 h sera annulé, sans e-mail pour le prévenir.',
      ),
    ).toBeInTheDocument();
  });

  it('keeps the customer when the deletion is cancelled or fails', async () => {
    stubCustomers([camille], { [`DELETE /customers/${camille.id}`]: () => new Response(null, { status: 500 }) });
    renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Supprimer' }));
    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(
      "La suppression n'a pas abouti. Réessayez.",
    );
    expect(screen.getByText('Durand Camille')).toBeInTheDocument();
  });
});
