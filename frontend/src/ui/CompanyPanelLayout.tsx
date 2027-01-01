import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { HOME_PATH } from '../common/homePath';
import { Activities } from './Activities';
import { AdminAccess } from './AdminAccess';
import { CompanyBrand } from './CompanyBrand';
import styles from './CompanyPanelLayout.module.css';

interface CompanyPanelLayoutProps {
  /** Where the administrators sign in. */
  adminSignInPath: string;
  /** What the visitor or the customer does, in the panel. */
  children: ReactNode;
}

/**
 * The company and what it does on the dark side, as on the home page, and a white panel beside it. The home page and the
 * sign-in of the customers share it, so that going from one to the other only changes the panel.
 */
export function CompanyPanelLayout({ adminSignInPath, children }: CompanyPanelLayoutProps) {
  const { t } = useTranslation();
  return (
    <main className={styles.page}>
      <div className={styles.presentation}>
        <CompanyBrand homePath={HOME_PATH} />
        <div className={styles.content}>
          <h1 className={styles.title}>{t('company.title')}</h1>
          <div className={styles.activities}>
            <Activities />
          </div>
        </div>
      </div>
      <div className={styles.side}>
        <div className={styles.panel}>{children}</div>
        <AdminAccess path={adminSignInPath} />
      </div>
    </main>
  );
}
