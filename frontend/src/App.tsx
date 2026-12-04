import { createBrowserRouter, RouterProvider } from 'react-router';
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
    children: [{ index: true, element: <WelcomePage /> }],
  },
]);

export function App() {
  return <RouterProvider router={router} />;
}
