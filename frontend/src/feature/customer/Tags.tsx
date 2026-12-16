import { useTranslation } from 'react-i18next';
import styles from './CustomersPage.module.css';

/** The appliances chosen, as tags, or a dash for the customers added before they were recorded. */
export function Tags({ labels, className }: { labels: string[]; className: string | undefined }) {
  const { t } = useTranslation();
  if (labels.length === 0) {
    return <span className={styles.noAppliance}>{t('customers.field.missing')}</span>;
  }
  return (
    <ul className={styles.tags}>
      {labels.map((label) => (
        <li key={label} className={className}>
          {label}
        </li>
      ))}
    </ul>
  );
}
