import { useTranslation } from 'react-i18next';
import { createBrowserRouter, RouterProvider } from 'react-router';
import { StatusBanner } from './feature/status/StatusBanner';

function HomePage() {
  const { t } = useTranslation();
  return (
    <main>
      <h1>{t('app.title')}</h1>
      <StatusBanner />
    </main>
  );
}

const router = createBrowserRouter([{ path: '/', element: <HomePage /> }]);

export function App() {
  return <RouterProvider router={router} />;
}
