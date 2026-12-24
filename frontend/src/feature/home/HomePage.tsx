import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { AppLogo } from '../../ui/AppLogo';
import darkLink from '../../ui/DarkLink.module.css';
import { SIGN_IN_PATH } from '../auth/signInPath';
import { useSession } from '../auth/useSession';
import { Activities } from './Activities';
import { CallLink } from './CallLink';
import styles from './HomePage.module.css';
import { useCompany } from './useCompany';

/**
 * The public page of the company. It shows at once, without waiting for the server, which may be asleep: only an
 * administrator already signed in then goes on to the app, at the given address. The phone number shows once the server
 * answers.
 */
export function HomePage({ appPath }: { appPath: string }) {
  const { t } = useTranslation();
  const { data: session } = useSession();
  const { data: company } = useCompany();

  if (session?.signedInAs === 'administrator') {
    return <Navigate to={appPath} replace />;
  }
  return (
    <div className={styles.page}>
      <header className={styles.brand}>
        <AppLogo size={28} />
        <span className={styles.companyName}>{t('company.name')}</span>
      </header>
      <main className={styles.content}>
        <div>
          <h1 className={styles.title}>{t('home.title')}</h1>
          <p className={styles.intro}>{t('home.intro')}</p>
          {company?.phone !== undefined && <CallLink phone={company.phone} />}
        </div>
        <Activities />
      </main>
      <footer className={styles.footer}>
        <Link className={darkLink.link} to={SIGN_IN_PATH}>
          {t('home.adminSignIn')}
        </Link>
      </footer>
    </div>
  );
}
