import { createBrowserRouter, Navigate, RouterProvider } from 'react-router';
import { AdminsPage, ADMINS_PATH } from './feature/admin/AdminsPage';
import { RequireAdmin, SIGN_IN_PATH } from './feature/auth/RequireAdmin';
import { SignInPage } from './feature/auth/SignInPage';
import { CUSTOMERS_PATH } from './feature/customer/customerPaths';
import { CustomersPage } from './feature/customer/CustomersPage';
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
      { path: ADMINS_PATH, element: <AdminsPage /> },
    ],
  },
]);

export function App() {
  return <RouterProvider router={router} />;
}
