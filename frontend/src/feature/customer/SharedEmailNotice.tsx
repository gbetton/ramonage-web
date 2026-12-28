import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import styles from './SharedEmailNotice.module.css';

interface SharedEmailNoticeProps {
  /** How many customers have the e-mail address of another one. */
  count: number;
  /** Whether the list shows only them. */
  shown: boolean;
  /** Shows only them, or every customer again. */
  onToggle: () => void;
}

/**
 * Above the list of customers: some have the same e-mail address, since before the form refused it. They cannot open a
 * customer account until an administrator corrects a record.
 */
export function SharedEmailNotice({ count, shown, onToggle }: SharedEmailNoticeProps) {
  const { t } = useTranslation();
  return (
    <div className={styles.notice}>
      <p className={styles.text}>
        <strong>{t('customers.sharedEmail.title', { count })}</strong> {t('customers.sharedEmail.text')}
      </p>
      <button type="button" className={buttons.secondary} onClick={onToggle}>
        {shown ? t('customers.sharedEmail.showAll') : t('customers.sharedEmail.show')}
      </button>
    </div>
  );
}
