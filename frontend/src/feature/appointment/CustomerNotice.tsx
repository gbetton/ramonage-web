import { Trans, useTranslation } from 'react-i18next';
import type { Appointment } from './useAppointments';
import styles from './CustomerNotice.module.css';

/** In the confirmation of a move: an email will tell the customer, or the administrator must call them. */
export function CustomerNotice({ customer }: { customer: Appointment['customer'] }) {
  const { t } = useTranslation();
  return customer.hasEmail ? (
    <p className={styles.notice}>{t('appointments.moveDialog.email')}</p>
  ) : (
    <CallCustomerNotice phone={customer.phone} />
  );
}

/** The customer has no email address: the administrator must call them. */
export function CallCustomerNotice({ phone }: { phone: string }) {
  return (
    <p className={styles.warning}>
      <Trans i18nKey="appointments.callCustomer" values={{ phone }} components={{ phone: <strong /> }} />
    </p>
  );
}
