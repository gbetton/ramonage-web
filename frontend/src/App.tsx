import { createBrowserRouter, RouterProvider } from 'react-router';
import { AdminsPage, ADMINS_PATH } from './feature/admin/AdminsPage';
import { RequireAdmin, SIGN_IN_PATH } from './feature/auth/RequireAdmin';
import { SignInPage } from './feature/auth/SignInPage';
import { AppShell } from './feature/shell/AppShell';
import { WelcomePage } from './feature/shell/WelcomePage';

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
      { index: true, element: <WelcomePage /> },
      { path: ADMINS_PATH, element: <AdminsPage /> },
    ],
  },
]);

export function App() {
  return <RouterProvider router={router} />;
}
