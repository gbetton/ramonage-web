import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { AppLogo } from './AppLogo';
import styles from './BrandScreen.module.css';

/** The name shown under the logo: the company's to the visitors and the customers, the app's to the administrators. */
export type Brand = 'company.name' | 'app.title';

/** The dark screen shown outside the pages, while they open or to sign in: the logo and a name, then the rest. */
export function BrandScreen({ brand, children }: { brand: Brand; children: ReactNode }) {
  const { t } = useTranslation();
  return (
    <main className={styles.page}>
      <div className={styles.brand}>
        <AppLogo size={40} />
        <span className={styles.name}>{t(brand)}</span>
      </div>
      {children}
    </main>
  );
}
