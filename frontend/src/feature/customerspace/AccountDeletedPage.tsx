import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, Navigate, useLocation } from 'react-router';
import { HOME_PATH } from '../../common/homePath';
import { SESSION_QUERY_KEY } from '../auth/useSession';
import styles from './AccountDeletedPage.module.css';
import { CUSTOMER_SPACE_PATH } from './customerSpacePaths';

/** What the space tells this page, once the account is deleted. */
export interface AccountDeletedState {
  deleted: true;
}

/** Tells a customer that their account is deleted; opened in any other way, it leads to the space. */
export function AccountDeletedPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const deleted = (useLocation().state as AccountDeletedState | null)?.deleted === true;

  // The session ended with the account.
  useEffect(() => {
    if (deleted) {
      void queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY });
    }
  }, [deleted, queryClient]);

  if (!deleted) {
    return <Navigate to={CUSTOMER_SPACE_PATH} replace />;
  }
  return (
    <main className={styles.page}>
      <div className={styles.content}>
        <h1 className={styles.title}>{t('customerSpace.account.deletedTitle')}</h1>
        <p className={styles.text}>{t('customerSpace.account.deletedText')}</p>
        <Link to={HOME_PATH} className={styles.home}>
          {t('customerSpace.account.home')}
        </Link>
      </div>
    </main>
  );
}
