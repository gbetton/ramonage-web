import { useTranslation } from 'react-i18next';
import styles from './LastSyncPill.module.css';
import { relativeDay } from './syncDates';
import { useContactSync } from './useContactSync';

/**
 * When a customer change last reached Google Contacts: green with its day and time while the account is connected,
 * grey before any success or once the account is not connected any more. Nothing while it is unknown.
 */
export function LastSyncPill() {
  const { t } = useTranslation();
  const sync = useContactSync();
  if (sync.data === undefined) {
    return null;
  }
  const { connected, lastSuccessAt } = sync.data;
  const when = connected && lastSuccessAt !== undefined ? relativeDay(lastSuccessAt, new Date()) : undefined;
  return (
    <span className={when === undefined ? styles.never : styles.synced} title={t('contactSync.pill.title')}>
      {when === undefined ? t('contactSync.pill.never') : t(`contactSync.pill.${when.day}`, when)}
    </span>
  );
}
