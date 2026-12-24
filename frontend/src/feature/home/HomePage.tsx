import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { AppLogo } from '../../ui/AppLogo';
import { SIGN_IN_PATH } from '../auth/signInPath';
import { useSession } from '../auth/useSession';
import { Activities } from './Activities';
import { CallLink } from './CallLink';
import styles from './HomePage.module.css';
import { HomePanel } from './HomePanel';
import { useCompany } from './useCompany';

/**
 * The public page of the company. It shows at once, without waiting for the server, which may be asleep: only an
 * administrator already signed in then goes on to the app, at the given address. The phone number shows once the server
 * answers. Beside what the company does, a panel leads to an appointment.
 */
export function HomePage({ appPath }: { appPath: string }) {
  const { t } = useTranslation();
  const { data: session } = useSession();
  const { data: company } = useCompany();

  if (session?.signedInAs === 'administrator') {
    return <Navigate to={appPath} replace />;
  }
  return (
    <main className={styles.page}>
      <div className={styles.presentation}>
        <div className={styles.brand}>
          <AppLogo size={28} />
          <span className={styles.companyName}>{t('company.name')}</span>
        </div>
        <div className={styles.content}>
          <div>
            <h1 className={styles.title}>{t('home.title')}</h1>
            <p className={styles.intro}>{t('home.intro')}</p>
            {company?.phone !== undefined && <CallLink phone={company.phone} />}
          </div>
          <Activities />
        </div>
      </div>
      <div className={styles.side}>
        <div className={styles.panel}>
          <HomePanel companyPhone={company?.phone} />
        </div>
        <div className={styles.footer}>
          <Link className={styles.adminLink} to={SIGN_IN_PATH}>
            {t('home.adminSignIn')}
          </Link>
        </div>
      </div>
    </main>
  );
}
