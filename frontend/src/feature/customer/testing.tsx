import { renderRoutes } from '../../test/api';
import { CustomersPage } from './CustomersPage';

/** Shows the customers page at the given address, with the routes of the app: the list, a selected customer, the agenda. */
export function renderCustomersPage(url = '/clients') {
  return renderRoutes(
    [
      { path: '/clients', element: <CustomersPage /> },
      { path: '/clients/:customerId', element: <CustomersPage /> },
      // Where a scheduled appointment is shown.
      { path: '/rendez-vous', element: <h1>Agenda</h1> },
    ],
    url,
  );
}
