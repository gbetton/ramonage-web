import { createBrowserRouter, RouterProvider } from 'react-router';
import { ADMINS_PATH } from './feature/admin/adminPaths';
import { AdminsPage } from './feature/admin/AdminsPage';
import { APPOINTMENTS_PATH } from './feature/appointment/appointmentPaths';
import { AppointmentsPage } from './feature/appointment/AppointmentsPage';
import { CustomerAppointmentsPage } from './feature/appointment/CustomerAppointmentsPage';
import { RequireAdmin } from './feature/auth/RequireAdmin';
import { SIGN_IN_PATH } from './feature/auth/signInPath';
import { SignInPage } from './feature/auth/SignInPage';
import { HISTORY_PATH } from './feature/contacts/contactSyncPaths';
import { HistoryPage } from './feature/history/HistoryPage';
import { CUSTOMERS_PATH } from './feature/customer/customerPaths';
import { CustomersPage } from './feature/customer/CustomersPage';
import { HomePage } from './feature/home/HomePage';
import { ROUTE_PATH } from './feature/route/routePaths';
import { RoutePage } from './feature/route/RoutePage';
import { SampleDataPage } from './feature/sample/SampleDataPage';
import { SAMPLE_DATA_PATH } from './feature/sample/samplePaths';
import { AppShell } from './feature/shell/AppShell';

const router = createBrowserRouter([
  { path: '/', element: <HomePage appPath={CUSTOMERS_PATH} /> },
  { path: SIGN_IN_PATH, element: <SignInPage appPath={CUSTOMERS_PATH} /> },
  {
    element: (
      <RequireAdmin>
        <AppShell />
      </RequireAdmin>
    ),
    children: [
      { path: CUSTOMERS_PATH, element: <CustomersPage /> },
      { path: `${CUSTOMERS_PATH}/:customerId`, element: <CustomersPage /> },
      { path: `${CUSTOMERS_PATH}/:customerId${APPOINTMENTS_PATH}`, element: <CustomerAppointmentsPage /> },
      { path: APPOINTMENTS_PATH, element: <AppointmentsPage /> },
      { path: ROUTE_PATH, element: <RoutePage /> },
      { path: HISTORY_PATH, element: <HistoryPage /> },
      { path: ADMINS_PATH, element: <AdminsPage /> },
      { path: SAMPLE_DATA_PATH, element: <SampleDataPage /> },
    ],
  },
]);

export function App() {
  return <RouterProvider router={router} />;
}
