import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { customerAppointmentsPath } from '../appointment/appointmentPaths';
import { CustomerAppointmentDates } from '../appointment/CustomerAppointmentDates';
import buttons from '../../ui/Button.module.css';
import styles from './CustomersPage.module.css';
import { HEATING_SYSTEMS, INSERT_TYPES } from './customerForm';
import { fullName } from './customerText';
import type { Customer } from './useCustomers';

interface CustomerDetailsProps {
  customer: Customer;
  onSchedule: () => void;
  onEdit: () => void;
  onDelete: () => void;
}

/** The details of the selected customer, next to the list. */
export function CustomerDetails({ customer, onSchedule, onEdit, onDelete }: CustomerDetailsProps) {
  const { t } = useTranslation();
  return (
    <section className={styles.details} aria-labelledby="customer-details-title">
      <div className={styles.detailsHeader}>
        <div className={styles.detailsActions}>
          <button type="button" className={styles.schedule} onClick={onSchedule}>
            <CalendarIcon />
            {t('customers.schedule')}
          </button>
          <button type="button" className={buttons.dark} onClick={onEdit}>
            {t('customers.edit')}
          </button>
          <button type="button" className={buttons.dangerOutline} onClick={onDelete}>
            {t('customers.delete')}
          </button>
        </div>
        <h2 id="customer-details-title" className={styles.detailsTitle}>
          {fullName(customer)}
        </h2>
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
        <CustomerAppointmentDates customerId={customer.id} linkClassName={styles.appointmentLink} />
      </dl>
      <div className={styles.appliances}>
        <h3 className={styles.appliancesTitle}>{t('customers.field.appliances')}</h3>
        <div className={styles.applianceLabel}>{t('customers.field.inserts')}</div>
        <Tags
          className={styles.insertTag}
          labels={INSERT_TYPES.filter((type) => customer.inserts.includes(type)).map((type) =>
            t(`customers.appliance.insert.${type}`),
          )}
        />
        <div className={styles.applianceLabel}>{t('customers.field.heatingSystems')}</div>
        <Tags
          className={styles.heatingTag}
          labels={HEATING_SYSTEMS.filter((system) => customer.heatingSystems.includes(system)).map((system) =>
            t(`customers.appliance.heatingSystem.${system}`),
          )}
        />
        <div className={styles.fluePipe}>
          <span className={styles.applianceLabel}>{t('customers.field.fluePipe')}</span>{' '}
          <strong>
            {customer.fluePipe ? t('customers.appliance.fluePipe.yes') : t('customers.appliance.fluePipe.no')}
          </strong>
        </div>
      </div>
      {customer.notes !== undefined && (
        <div className={styles.notes}>
          <span className={styles.notesLabel}>{t('customers.field.notes')}</span>
          {customer.notes}
        </div>
      )}
      <Link to={customerAppointmentsPath(customer.id)} className={styles.history}>
        <CalendarIcon />
        {t('appointments.customerHistory.open')}
      </Link>
    </section>
  );
}

/** The appliances chosen, as tags, or a dash for the customers added before they were recorded. */
function Tags({ labels, className }: { labels: string[]; className: string | undefined }) {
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
