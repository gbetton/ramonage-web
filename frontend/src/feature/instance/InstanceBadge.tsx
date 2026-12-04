import { useTranslation } from 'react-i18next';
import styles from './InstanceBadge.module.css';
import { useInstance } from './useInstance';

/** Shows which instance (test or production) the page belongs to; meant for a dark background. */
export function InstanceBadge() {
  const { t } = useTranslation();
  const { data } = useInstance();

  if (data === undefined) {
    return null;
  }
  return <span className={`${styles.badge} ${styles[data.id]}`}>{t(`instance.${data.id}`)}</span>;
}
