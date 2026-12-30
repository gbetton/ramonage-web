import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { components } from '../../api/schema';
import { noAnswer, renderRoutes, stubApi } from '../../test/api';
import type { Customer } from '../customer/useCustomers';
import { CallbackRequestsPage } from './CallbackRequestsPage';
import { callbackRequestReads } from './testing';

type ReceivedCallbackRequest = components['schemas']['ReceivedCallbackRequest'];

const both: ReceivedCallbackRequest = {
  id: '6f1c1f0e-0000-4000-8000-000000000001',
  services: ['chimney-sweeping', 'roof-cleaning'],
  inserts: ['wood', 'gas'],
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
  inserts: [],
  lastName: 'Faure',
  firstName: 'Inès',
  phone: '+33 6 39 98 94 35',
  town: 'Thônes',
  sentAt: '2026-12-24T18:42:00',
};

const customer: Customer = {
  id: '11111111-1111-4111-8111-111111111111',
  firstName: 'Marc',
  lastName: 'Perrin',
  phone: '06 39 98 72 46',
  address: 'Rumilly',
  inserts: ['wood', 'gas'],
  fluePipe: false,
  heatingSystems: [],
  createdAt: '2026-12-26T09:00:00Z',
  updatedAt: '2026-12-26T09:00:00Z',
};
const routes = [
  { path: '/demandes-de-rappel', element: <CallbackRequestsPage /> },
  { path: '/clients/:customerId', element: <h1>Fiche du client</h1> },
];

/** A back end that keeps the requests, and applies the changes unless it fails. */
function stubRequests(initial: ReceivedCallbackRequest[], failing = false) {
  let requests = initial;
  const change = (id: string) => async (request: Request) => {
    if (failing) {
      return new Response(null, { status: 500 });
    }
    const { handled } = (await request.json()) as { handled: boolean };
    requests = requests.map((kept) => {
      if (kept.id !== id) {
        return kept;
      }
      const changed: ReceivedCallbackRequest = { ...kept, handledAt: '2026-12-25T10:20:00' };
      if (!handled) {
        delete changed.handledAt;
      }
      return changed;
    });
    return new Response(null, { status: 204 });
  };
  stubApi({
    ...callbackRequestReads(() => requests),
    ...Object.fromEntries(initial.map(({ id }) => [`PATCH /callback-requests/${id}`, change(id)])),
  });
  renderRoutes(routes, '/demandes-de-rappel');
}

function renderPage(requests: ReceivedCallbackRequest[]) {
  stubApi(callbackRequestReads(() => requests));
  renderRoutes(routes, '/demandes-de-rappel');
}

function renderPageAnswering(answer: () => Response | Promise<Response>) {
  stubApi({ 'GET /callback-requests/page': answer });
  renderRoutes(routes, '/demandes-de-rappel');
}

/** As many requests, named "Demande 01" and so on, in the order of the list. */
function numbered(count: number, common: Partial<ReceivedCallbackRequest> = {}): ReceivedCallbackRequest[] {
  return Array.from({ length: count }, (_, index) => {
    const number = String(index + 1).padStart(2, '0');
    return {
      ...roof,
      id: `${common.handledAt === undefined ? 'waiting' : 'handled'}-${number}`,
      lastName: `Demande ${number}`,
      ...common,
    };
  });
}

/** The names shown, from top to bottom, in each table. */
function shownNames() {
  // The rest of the page is hidden from the roles while a dialog is open.
  return screen.getAllByRole('table', { hidden: true }).map((table) => {
    const [, ...rows] = within(table).getAllByRole('row', { hidden: true });
    return rows.map((row) => within(row).getAllByRole('cell', { hidden: true })[1]?.textContent);
  });
}

describe('CallbackRequestsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the requests in the order given, with everything the visitor gave and the date', async () => {
    renderPage([both, roof]);

    expect(await screen.findByRole('heading', { name: /^Demandes de rappel\s*2$/ })).toBeInTheDocument();
    const [, ...rows] = screen.getAllByRole('row');
    const cells = rows.map((row) =>
      within(row)
        .getAllByRole('cell')
        .map((cell) => cell.textContent),
    );
    expect(cells).toEqual([
      [
        'mar. 22 déc. 2026, 8 h 05',
        'Perrin Marc',
        '06 39 98 72 46',
        'Rumilly',
        'RamonageNettoyage de toitInsert : bois, gaz',
        '',
      ],
      ['jeu. 24 déc. 2026, 18 h 42', 'Faure Inès', '+33 6 39 98 94 35', 'Thônes', 'Nettoyage de toit', ''],
    ]);
  });

  it('calls the visitor from their number', async () => {
    renderPage([both]);

    expect(await screen.findByRole('link', { name: '06 39 98 72 46' })).toHaveAttribute('href', 'tel:0639987246');
  });

  it('marks a request as handled once confirmed, and lists it under the others', async () => {
    stubRequests([both, roof]);
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Marquer comme traitée la demande de Perrin Marc' }));
    const dialog = screen.getByRole('dialog', { name: 'Demande traitée ?' });
    expect(dialog).toHaveTextContent('La demande de Perrin Marc passera dans les demandes traitées');
    await user.click(within(dialog).getByRole('button', { name: 'Traitée' }));

    expect(await screen.findByRole('heading', { name: /^Traitées\s*1$/ })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /^Demandes de rappel\s*1$/ })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    const [waiting, handled] = screen.getAllByRole('table');
    expect(waiting).toHaveTextContent('Faure Inès');
    expect(waiting).not.toHaveTextContent('Perrin Marc');
    expect(handled).toHaveTextContent('Traitée le');
    expect(handled).toHaveTextContent('ven. 25 déc. 2026, 10 h 20');
    expect(handled).toHaveTextContent('Perrin Marc');
  });

  it('leaves the request to handle when the confirmation is cancelled', async () => {
    stubRequests([both]);
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /^Marquer comme traitée/ }));
    await user.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: /^Traitées/ })).not.toBeInTheDocument();
  });

  it('creates the customer from a form filled in with the request, then opens their page', async () => {
    let sent: unknown;
    const created = { ...customer, lastName: 'Perrin-Blanc' };
    stubApi({
      ...callbackRequestReads(() => [both]),
      [`POST /callback-requests/${both.id}/customer`]: async (request) => {
        sent = await request.json();
        return Response.json(created, { status: 201 });
      },
      'GET /addresses': () => Response.json([]),
    });
    const router = renderRoutes(routes, '/demandes-de-rappel');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Créer le client Perrin Marc' }));
    const dialog = screen.getByRole('dialog', { name: 'Nouveau client' });
    expect(within(dialog).getByRole('button', { name: 'Bois' })).toHaveAttribute('aria-pressed', 'true');
    await user.type(within(dialog).getByLabelText('Nom *'), '-Blanc');
    await user.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('heading', { name: 'Fiche du client' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/clients/${customer.id}`);
    expect(sent).toEqual({
      firstName: 'Marc',
      lastName: 'Perrin-Blanc',
      phone: '06 39 98 72 46',
      address: 'Rumilly',
      inserts: ['wood', 'gas'],
      fluePipe: false,
      heatingSystems: [],
    });
  });

  it('creates nothing when the form is cancelled, and leaves the request in the list', async () => {
    const fetchMock = stubApi({ ...callbackRequestReads(() => [both]) });
    renderRoutes(routes, '/demandes-de-rappel');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /^Créer le client/ }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Annuler' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /^Créer le client/ })).toBeInTheDocument();
    expect(fetchMock.mock.calls.filter(([request]) => request.method !== 'GET')).toEqual([]);
  });

  it('keeps the form open when the customer cannot be created', async () => {
    stubApi({
      ...callbackRequestReads(() => [both]),
      [`POST /callback-requests/${both.id}/customer`]: () =>
        Response.json({ code: 'customer_exists' }, { status: 409 }),
    });
    renderRoutes(routes, '/demandes-de-rappel');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /^Créer le client/ }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toBeInTheDocument();
  });

  it('tells under the field that the e-mail is already the one of another customer', async () => {
    stubApi({
      ...callbackRequestReads(() => [both]),
      [`POST /callback-requests/${both.id}/customer`]: () => Response.json({ code: 'email_used' }, { status: 409 }),
    });
    renderRoutes(routes, '/demandes-de-rappel');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /^Créer le client/ }));
    const email = within(screen.getByRole('dialog')).getByLabelText('E-mail');
    await user.type(email, 'camille.durand@example.com');
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    await vi.waitFor(() => {
      expect(email).toHaveAccessibleDescription("Cette adresse est déjà celle d'un autre client.");
    });
  });

  it('links a request to its customer, and only offers to create the missing ones', async () => {
    const handledAt = '2026-12-25T10:20:00';
    renderPage([
      { ...both, handledAt, customerId: customer.id },
      { ...roof, handledAt },
    ]);

    expect(await screen.findByRole('link', { name: 'Perrin Marc' })).toHaveAttribute('href', `/clients/${customer.id}`);
    expect(screen.queryByRole('button', { name: 'Créer le client Perrin Marc' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer le client Faure Inès' })).toBeInTheDocument();
  });

  it('leads to the customer who has the number, and does not offer to create them', async () => {
    const holder = { id: customer.id, firstName: 'Hugo', lastName: 'Arnaud' };
    renderPage([{ ...both, phoneCustomer: holder }, roof]);

    const link = await screen.findByRole('link', { name: 'Arnaud Hugo' });
    expect(link).toHaveAttribute('href', `/clients/${customer.id}`);
    expect(link.parentElement).toHaveTextContent('Client : Arnaud Hugo');
    expect(screen.queryByRole('link', { name: 'Perrin Marc' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Créer le client Perrin Marc' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Marquer comme traitée la demande de Perrin Marc' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer le client Faure Inès' })).toBeInTheDocument();
    expect(screen.getAllByText(/^Client :/)).toHaveLength(1);
  });

  it('names once the customer created from a request, when they still have its number', async () => {
    const { id, lastName } = customer;
    const handledAt = '2026-12-25T10:20:00';
    renderPage([{ ...both, handledAt, customerId: id, phoneCustomer: { id, firstName: 'Marc', lastName } }]);

    expect(await screen.findByRole('link', { name: 'Perrin Marc' })).toBeInTheDocument();
    expect(screen.queryByText(/^Client :/)).not.toBeInTheDocument();
  });

  it('puts a handled request back among the ones to handle', async () => {
    stubRequests([{ ...both, handledAt: '2026-12-25T10:20:00' }]);
    const user = userEvent.setup();

    expect(await screen.findByText('Aucune demande de rappel à traiter.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Remettre à traiter la demande de Perrin Marc' }));

    expect(await screen.findByRole('button', { name: /^Marquer comme traitée/ })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: /^Traitées/ })).not.toBeInTheDocument();
  });

  it('says when a request cannot be changed', async () => {
    stubRequests([both, { ...roof, handledAt: '2026-12-25T10:20:00' }], true);
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /^Remettre à traiter/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent("La demande n'a pas pu être remise à traiter.");

    await user.click(screen.getByRole('button', { name: /^Marquer comme traitée/ }));
    await user.click(screen.getByRole('button', { name: 'Traitée' }));
    expect(
      await within(screen.getByRole('dialog')).findByText(/n'a pas pu être marquée comme traitée/),
    ).toBeInTheDocument();
  });

  it('shows ten requests at a time, the handled ones after the last ones to handle', async () => {
    renderPage([...numbered(12), ...numbered(11, { handledAt: '2026-12-25T10:20:00', firstName: 'Zoé' })]);
    const user = userEvent.setup();

    const pages = await screen.findByRole('navigation', { name: 'Pages des demandes' });
    const next = within(pages).getByRole('button', { name: 'Page suivante' });
    expect(pages).toHaveTextContent('Page 1 sur 3');
    expect(within(pages).getByRole('button', { name: 'Page précédente' })).toBeDisabled();
    expect(shownNames()).toEqual([numbered(10).map(({ lastName }) => `${lastName} Inès`)]);
    expect(screen.queryByRole('heading', { name: /^Traitées/ })).not.toBeInTheDocument();

    await user.click(next);
    expect(await screen.findByRole('heading', { name: /^Traitées\s*11$/ })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /^Demandes de rappel\s*12$/ })).toBeInTheDocument();
    expect(shownNames()).toEqual([
      ['Demande 11 Inès', 'Demande 12 Inès'],
      numbered(8).map(({ lastName }) => `${lastName} Zoé`),
    ]);

    await user.click(next);
    await vi.waitFor(() => {
      expect(shownNames()).toEqual([['Demande 09 Zoé', 'Demande 10 Zoé', 'Demande 11 Zoé']]);
    });
    expect(next).toBeDisabled();
    expect(screen.getByRole('heading', { name: /^Demandes de rappel\s*12$/ })).toBeInTheDocument();
    expect(screen.queryByText(/^Aucune demande/)).not.toBeInTheDocument();
  });

  it('searches every request from the first page, then shows them all again', async () => {
    const handledAt = '2026-12-25T10:20:00';
    renderPage([...numbered(11), both, { ...both, id: 'handled', firstName: 'Élise', handledAt }]);
    const user = userEvent.setup();
    const pages = await screen.findByRole('navigation', { name: 'Pages des demandes' });
    await user.click(within(pages).getByRole('button', { name: 'Page suivante' }));
    expect(pages).toHaveTextContent('Page 2 sur 2');

    const field = screen.getByRole('searchbox', { name: 'Rechercher une demande' });
    await user.type(field, 'perrin');
    expect(await screen.findByRole('heading', { name: /^Demandes de rappel\s*1$/ })).toBeInTheDocument();
    expect(pages).toHaveTextContent('Page 1 sur 1');
    expect(shownNames()).toEqual([['Perrin Marc'], ['Perrin Élise']]);

    await user.clear(field);
    expect(await screen.findByRole('heading', { name: /^Demandes de rappel\s*12$/ })).toBeInTheDocument();
    expect(pages).toHaveTextContent('Page 1 sur 2');
  });

  it('says when no request matches the search, or only handled ones', async () => {
    renderPage([both, { ...roof, handledAt: '2026-12-25T10:20:00' }]);
    const user = userEvent.setup();
    const field = await screen.findByRole('searchbox', { name: 'Rechercher une demande' });

    await user.type(field, 'faure');
    expect(await screen.findByText('Aucune demande à traiter ne correspond à « faure ».')).toBeInTheDocument();
    expect(shownNames()).toEqual([['Faure Inès']]);

    await user.type(field, 'x');
    expect(await screen.findByText('Aucune demande ne correspond à « faurex ».')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('goes back to the last page when the one shown is gone', async () => {
    let requests = numbered(11);
    stubApi({
      ...callbackRequestReads(() => requests),
      'PATCH /callback-requests/waiting-11': () => {
        // Deleted meanwhile, with its customer or after 6 months.
        requests = requests.slice(0, 10);
        return new Response(null, { status: 404 });
      },
    });
    renderRoutes(routes, '/demandes-de-rappel');
    const user = userEvent.setup();
    const pages = await screen.findByRole('navigation', { name: 'Pages des demandes' });
    await user.click(within(pages).getByRole('button', { name: 'Page suivante' }));

    await user.click(
      await screen.findByRole('button', { name: 'Marquer comme traitée la demande de Demande 11 Inès' }),
    );
    await user.click(screen.getByRole('button', { name: 'Traitée' }));

    await vi.waitFor(() => {
      expect(pages).toHaveTextContent('Page 1 sur 1');
    });
    expect(shownNames()).toEqual([numbered(10).map(({ lastName }) => `${lastName} Inès`)]);
  });

  it('says that there is no request', async () => {
    renderPage([]);

    expect(await screen.findByText('Aucune demande de rappel.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Demandes de rappel' })).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('says that the requests are loading', async () => {
    renderPageAnswering(noAnswer);

    expect(await screen.findByText('Chargement…')).toBeInTheDocument();
    expect(screen.queryByText('Aucune demande de rappel.')).not.toBeInTheDocument();
  });

  it('says when the requests cannot be loaded', async () => {
    renderPageAnswering(() => new Response(null, { status: 500 }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "Les demandes de rappel n'ont pas pu être chargées. Rechargez la page.",
    );
  });
});
