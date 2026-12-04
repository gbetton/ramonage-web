import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import styles from './CustomersPage.module.css';
import { fullName } from './customerText';
import type { Customer } from './useCustomers';

interface CustomerDetailsProps {
  customer: Customer;
  onEdit: () => void;
  onDelete: () => void;
}

/** The details of the selected customer, next to the list. */
export function CustomerDetails({ customer, onEdit, onDelete }: CustomerDetailsProps) {
  const { t } = useTranslation();
  return (
    <section className={styles.details} aria-labelledby="customer-details-title">
      <div className={styles.detailsHeader}>
        <h2 id="customer-details-title" className={styles.detailsTitle}>
          {fullName(customer)}
        </h2>
        <div className={styles.detailsActions}>
          <button type="button" className={buttons.dark} onClick={onEdit}>
            {t('customers.edit')}
          </button>
          <button type="button" className={buttons.dangerOutline} onClick={onDelete}>
            {t('customers.delete')}
          </button>
        </div>
      </div>
      <dl className={styles.fields}>
        <div>
          <dt>{t('customers.field.phone')}</dt>
          <dd>{customer.phone}</dd>
        </div>
        <div>
          <dt>{t('customers.field.email')}</dt>
          <dd>{customer.email ?? t('customers.field.missing')}</dd>
        </div>
        <div className={styles.wide}>
          <dt>{t('customers.field.address')}</dt>
          <dd>{customer.address}</dd>
        </div>
      </dl>
      {customer.notes !== undefined && (
        <div className={styles.notes}>
          <span className={styles.notesLabel}>{t('customers.field.notes')}</span>
          {customer.notes}
        </div>
      )}
    </section>
  );
}
