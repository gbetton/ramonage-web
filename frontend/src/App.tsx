import { useTranslation } from 'react-i18next';
import { createBrowserRouter, RouterProvider } from 'react-router';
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

const router = createBrowserRouter([{ path: '/', element: <HomePage /> }]);

export function App() {
  return <RouterProvider router={router} />;
}
