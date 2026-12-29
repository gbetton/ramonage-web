import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { Tags } from '../../ui/Tags';
import { customerAppointmentsPath } from '../appointment/appointmentPaths';
import { CustomerAppointmentDates } from '../appointment/CustomerAppointmentDates';
import buttons from '../../ui/Button.module.css';
import header from '../../ui/DetailsHeader.module.css';
import textLink from '../../ui/TextLink.module.css';
import styles from './CustomersPage.module.css';
import { HEATING_SYSTEMS } from '../../common/heatingSystems';
import { INSERT_TYPES } from '../../common/insertTypes';
import { fullName } from './customerText';
import type { Customer } from './useCustomers';

interface CustomerDetailsProps {
  customer: Customer;
  onSchedule: () => void;
  onEdit: () => void;
  onDelete: () => void;
  onClose: () => void;
}

/** The details of the selected customer, next to the list, with a button that closes them. */
export function CustomerDetails({ customer, onSchedule, onEdit, onDelete, onClose }: CustomerDetailsProps) {
  const { t } = useTranslation();
  return (
    <section className={styles.details} aria-labelledby="customer-details-title">
      <div className={header.header}>
        <div className={header.actions}>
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
        <div className={header.titleRow}>
          <h2 id="customer-details-title" className={header.title}>
            {fullName(customer)}
          </h2>
          <button
            type="button"
            className={header.close}
            aria-label={t('customers.closeDetails', { name: fullName(customer) })}
            onClick={onClose}
          >
            <span aria-hidden="true">{t('dialog.closeSymbol')}</span>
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
        <CustomerAppointmentDates customerId={customer.id} linkClassName={textLink.link} />
      </dl>
      <div className={styles.appliances}>
        <h3 className={styles.appliancesTitle}>{t('customers.field.appliances')}</h3>
        <div className={styles.applianceLabel}>{t('customers.field.inserts')}</div>
        <Tags
          tone="ember"
          labels={INSERT_TYPES.filter((type) => customer.inserts.includes(type)).map((type) =>
            t(`customers.appliance.insert.${type}`),
          )}
        />
        <div className={styles.applianceLabel}>{t('customers.field.heatingSystems')}</div>
        <Tags
          tone="stone"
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
