import { renderRoutes, type ApiResponses } from '../../test/api';
import { fullName, sortName } from './customerText';
import type { Customer } from './useCustomers';
import { CustomersPage } from './CustomersPage';

/**
 * Shows the customers page at the given address, with the routes of the app: the list, a selected customer, its
 * appointments, the agenda.
 */
export function renderCustomersPage(url = '/clients') {
  return renderRoutes(
    [
      { path: '/clients', element: <CustomersPage /> },
      { path: '/clients/:customerId', element: <CustomersPage /> },
      // The history of a customer's appointments.
      { path: '/clients/:customerId/rendez-vous', element: <h1>Rendez-vous du client</h1> },
      // Where a scheduled appointment is shown.
      { path: '/rendez-vous', element: <h1>Agenda</h1> },
    ],
    url,
  );
}

/**
 * The reads of a back end whose customers are [current] at each request: the whole list, the pages of ten, searched as
 * the back end does, and each of [known] by its id, until it is gone.
 */
export function customerReads(current: () => Customer[], known: Customer[]): ApiResponses {
  const one = Object.fromEntries(
    known.map((customer) => [
      `GET /customers/${customer.id}`,
      () => {
        const found = current().find((candidate) => candidate.id === customer.id);
        return found === undefined ? new Response(null, { status: 404 }) : Response.json(found);
      },
    ]),
  );
  return {
    'GET /customers': () => Response.json(current()),
    'GET /customers/page': (request) => {
      const query = new URL(request.url).searchParams;
      const page = Number(query.get('page') ?? '1');
      const found = current()
        .filter((customer) => matchesSearch(customer, query.get('search') ?? ''))
        .sort((a, b) => sortName(a).localeCompare(sortName(b)));
      return Response.json({ customers: found.slice((page - 1) * 10, page * 10), total: found.length, pageSize: 10 });
    },
    ...one,
  };
}

/** As the back end's simplified(): lower case, without accents nor spaces, "Élise  Martin" as "elise martin". */
function simplify(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
    .replace(/\s+/g, '');
}

/** Whether the customer's name, phone, e-mail or address contains the text searched, as the back end searches. */
export function matchesSearch(customer: Customer, search: string): boolean {
  const wanted = simplify(search);
  if (wanted === '') {
    return true;
  }
  return [fullName(customer), sortName(customer), customer.phone, customer.email ?? '', customer.address].some(
    (field) => simplify(field).includes(wanted),
  );
}
