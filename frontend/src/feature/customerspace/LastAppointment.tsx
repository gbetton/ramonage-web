import { useTranslation } from 'react-i18next';
import { CalendarIcon } from '../../ui/CalendarIcon';
import styles from './LastAppointment.module.css';
import type { SpaceCustomer } from './useSpaceCustomer';
import { visitText } from './visitText';

/** When the last visit took place, on a line, or that there was none. */
export function LastAppointment({ appointment }: { appointment: SpaceCustomer['lastAppointment'] }) {
  const { t } = useTranslation();
  return (
    <p className={styles.appointment}>
      <CalendarIcon />
      <span>{t('customerSpace.lastAppointment')}</span>{' '}
      <strong>
        {appointment === undefined
          ? t('appointments.customerDates.none')
          : visitText(t, new Date(appointment.startsAt))}
      </strong>
    </p>
  );
}
