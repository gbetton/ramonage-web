import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { useCompany } from '../../common/useCompany';
import { CompanyBrand } from '../../ui/CompanyBrand';
import { SIGN_IN_PATH } from '../auth/signInPath';
import { useSession } from '../auth/useSession';
import { Activities } from './Activities';
import { CallLink } from './CallLink';
import styles from './HomePage.module.css';
import { HomePanel } from './HomePanel';

/**
 * The public page of the company, shown while the public site is open (see RequirePublicSite). An administrator already
 * signed in goes on to the app, at [appPath]. The phone number shows once the server gives it. Beside what the
 * company does, a panel leads to an appointment and, while the customer accounts are open, to the customers' sign-in, at
 * [customerSignInPath].
 */
export function HomePage({ appPath, customerSignInPath }: { appPath: string; customerSignInPath: string }) {
  const { t } = useTranslation();
  const { data: session } = useSession();
  const { data: company } = useCompany();

  if (session?.signedInAs === 'administrator') {
    return <Navigate to={appPath} replace />;
  }
  return (
    <main className={styles.page}>
      <div className={styles.presentation}>
        <CompanyBrand />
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
          <HomePanel
            companyPhone={company?.phone}
            customerSignInPath={session?.customerAccountOpen === true ? customerSignInPath : undefined}
          />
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
