import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { HOME_PATH } from '../../common/homePath';
import { CompanyBrand } from '../../ui/CompanyBrand';
import styles from './CustomerSignInLayout.module.css';

/** The company on the dark side, as on the home page, and what the customer does in the white panel beside it. */
export function CustomerSignInLayout({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  return (
    <main className={styles.page}>
      <div className={styles.presentation}>
        <CompanyBrand homePath={HOME_PATH} />
        <div className={styles.content}>
          <h1 className={styles.title}>{t('customerSignIn.title')}</h1>
          <p className={styles.intro}>{t('customerSignIn.intro')}</p>
        </div>
      </div>
      <div className={styles.side}>{children}</div>
    </main>
  );
}
