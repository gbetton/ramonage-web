import { renderRoutes } from '../../test/api';
import { CustomersPage } from './CustomersPage';

/** Shows the customers page at the given address, with the routes of the app: the list and a selected customer. */
export function renderCustomersPage(url = '/clients') {
  return renderRoutes(
    [
      { path: '/clients', element: <CustomersPage /> },
      { path: '/clients/:customerId', element: <CustomersPage /> },
    ],
    url,
  );
}
