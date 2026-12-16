import { createBrowserRouter, Navigate, RouterProvider } from 'react-router';
import { AdminsPage, ADMINS_PATH } from './feature/admin/AdminsPage';
import { APPOINTMENTS_PATH } from './feature/appointment/appointmentPaths';
import { AppointmentsPage } from './feature/appointment/AppointmentsPage';
import { CustomerAppointmentsPage } from './feature/appointment/CustomerAppointmentsPage';
import { RequireAdmin, SIGN_IN_PATH } from './feature/auth/RequireAdmin';
import { SignInPage } from './feature/auth/SignInPage';
import { HISTORY_PATH } from './feature/contacts/contactSyncPaths';
import { HistoryPage } from './feature/history/HistoryPage';
import { CUSTOMERS_PATH } from './feature/customer/customerPaths';
import { CustomersPage } from './feature/customer/CustomersPage';
import { ROUTE_PATH } from './feature/route/routePaths';
import { RoutePage } from './feature/route/RoutePage';
import { SampleDataPage } from './feature/sample/SampleDataPage';
import { SAMPLE_DATA_PATH } from './feature/sample/samplePaths';
import { AppShell } from './feature/shell/AppShell';

const router = createBrowserRouter([
  { path: SIGN_IN_PATH, element: <SignInPage /> },
  {
    path: '/',
    element: (
      <RequireAdmin>
        <AppShell />
      </RequireAdmin>
    ),
    children: [
      // The customers are the home page.
      { index: true, element: <Navigate to={CUSTOMERS_PATH} replace /> },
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
