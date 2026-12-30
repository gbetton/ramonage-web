import { useTranslation } from 'react-i18next';
import { NavLink, Outlet } from 'react-router';
import { ADMINS_PATH } from '../admin/adminPaths';
import { APPOINTMENTS_PATH } from '../appointment/appointmentPaths';
import { HISTORY_PATH } from '../contacts/contactSyncPaths';
import { useInstance } from '../instance/useInstance';
import { APPOINTMENT_REQUESTS_PATH } from '../requests/appointmentRequestPaths';
import { CALLBACK_REQUESTS_PATH } from '../requests/callbackRequestPaths';
import { useWaitingCounts } from '../requests/useWaitingCounts';
import { SAMPLE_DATA_PATH } from '../sample/samplePaths';
import { CUSTOMERS_PATH } from '../customer/customerPaths';
import { useCurrentAdmin } from '../auth/useCurrentAdmin';
import { useSignOut } from '../auth/useSignOut';
import { AppLogo } from '../../ui/AppLogo';
import styles from './AppShell.module.css';

/** The frame of the signed-in app: the sidebar with the pages and the account, and the current page. */
export function AppShell() {
  const { t } = useTranslation();
  const { data: admin } = useCurrentAdmin();
  const signOut = useSignOut();
  const { data: instance } = useInstance();
  const { appointmentRequests, callbackRequests } = useWaitingCounts();

  return (
    <div className={styles.shell}>
      <nav className={styles.sidebar} aria-label={t('shell.navigation')}>
        <div className={styles.brand}>
          <AppLogo size={24} />
          <span className={styles.appName}>{t('app.shortTitle')}</span>
        </div>
        <div className={styles.links}>
          <NavLink to={CUSTOMERS_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.customers')}
          </NavLink>
          <NavLink to={APPOINTMENTS_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.appointments')}
          </NavLink>
          <NavLink
            to={APPOINTMENT_REQUESTS_PATH}
            className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}
            aria-label={
              appointmentRequests > 0
                ? t('shell.appointmentRequestsToHandle', { number: appointmentRequests })
                : undefined
            }
          >
            {t('shell.links.appointmentRequests')}
            {appointmentRequests > 0 && <span className={styles.badge}>{appointmentRequests}</span>}
          </NavLink>
          <NavLink
            to={CALLBACK_REQUESTS_PATH}
            className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}
            aria-label={
              callbackRequests > 0 ? t('shell.callbackRequestsToHandle', { number: callbackRequests }) : undefined
            }
          >
            {t('shell.links.callbackRequests')}
            {callbackRequests > 0 && <span className={styles.badge}>{callbackRequests}</span>}
          </NavLink>
          <NavLink to={HISTORY_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.history')}
          </NavLink>
          <NavLink to={ADMINS_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.admins')}
          </NavLink>
          {/* On the test instance only: the production instance refuses the sample data. */}
          {instance?.id === 'test' && (
            <>
              <hr className={styles.divider} />
              <NavLink to={SAMPLE_DATA_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
                {t('shell.links.sampleData')}
              </NavLink>
            </>
          )}
        </div>
        <div className={styles.account}>
          <span className={styles.email}>{admin?.email}</span>
          <button
            type="button"
            className={styles.signOut}
            disabled={signOut.isPending}
            onClick={() => {
              signOut.mutate();
            }}
          >
            {t('shell.signOut')}
          </button>
        </div>
      </nav>
      <main className={styles.main}>
        <Outlet />
      </main>
    </div>
  );
}
