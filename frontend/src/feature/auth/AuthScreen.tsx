import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { AppLogo } from '../../ui/AppLogo';
import styles from './SignInPage.module.css';

/** The dark screen shown outside the app, while it opens or to sign in: the logo and the name of the app, then the rest. */
export function AuthScreen({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  return (
    <main className={styles.page}>
      <div className={styles.brand}>
        <AppLogo size={40} />
        <span className={styles.appName}>{t('app.title')}</span>
      </div>
      {children}
    </main>
  );
}
