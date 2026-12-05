import { useTranslation } from 'react-i18next';
import { NavLink, Outlet } from 'react-router';
import { ADMINS_PATH } from '../admin/AdminsPage';
import { APPOINTMENTS_PATH } from '../appointment/appointmentPaths';
import { HISTORY_PATH } from '../contacts/contactSyncPaths';
import { CUSTOMERS_PATH } from '../customer/customerPaths';
import { useCurrentAdmin } from '../auth/useCurrentAdmin';
import { useSignOut } from '../auth/useSignOut';
import { InstanceBadge } from '../instance/InstanceBadge';
import { AppLogo } from './AppLogo';
import styles from './AppShell.module.css';

/** The frame of the signed-in app: the sidebar with the instance, the pages and the account, and the current page. */
export function AppShell() {
  const { t } = useTranslation();
  const { data: admin } = useCurrentAdmin();
  const signOut = useSignOut();

  return (
    <div className={styles.shell}>
      <nav className={styles.sidebar} aria-label={t('shell.navigation')}>
        <div className={styles.brand}>
          <AppLogo size={24} />
          <span className={styles.appName}>{t('app.shortTitle')}</span>
        </div>
        <div className={styles.instance}>
          <InstanceBadge />
        </div>
        <div className={styles.links}>
          <NavLink to={CUSTOMERS_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.customers')}
          </NavLink>
          <NavLink to={APPOINTMENTS_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.appointments')}
          </NavLink>
          <NavLink to={HISTORY_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.history')}
          </NavLink>
          <NavLink to={ADMINS_PATH} className={({ isActive }) => (isActive ? styles.activeLink : styles.link)}>
            {t('shell.links.admins')}
          </NavLink>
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
