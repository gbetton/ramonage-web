import { useTranslation } from 'react-i18next';
import { createBrowserRouter, RouterProvider } from 'react-router';
import { RequireAdmin, SIGN_IN_PATH } from './feature/auth/RequireAdmin';
import { SignInPage } from './feature/auth/SignInPage';
import { InstanceBadge } from './feature/instance/InstanceBadge';
import { StatusBanner } from './feature/status/StatusBanner';
import styles from './HomePage.module.css';

function HomePage() {
  const { t } = useTranslation();
  return (
    <main className={styles.page}>
      <h1 className={styles.title}>{t('app.title')}</h1>
      <InstanceBadge />
      <StatusBanner />
    </main>
  );
}

const router = createBrowserRouter([
  { path: SIGN_IN_PATH, element: <SignInPage /> },
  {
    path: '/',
    element: (
      <RequireAdmin>
        <HomePage />
      </RequireAdmin>
    ),
  },
]);

export function App() {
  return <RouterProvider router={router} />;
}
