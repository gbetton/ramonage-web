import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { inFrance } from '../../common/franceTime';
import { savedAppointmentPath } from './appointmentPaths';
import { dateAndTime } from './appointmentText';
import { useAppointmentDates, type AppointmentDate } from './useAppointments';

interface CustomerAppointmentDatesProps {
  customerId: string;
  /** The class of the link to the agenda. */
  linkClassName: string | undefined;
}

/**
 * The next and the most recent appointment of a customer, as two label/value pairs of the list of its details: each a
 * link to the agenda on that appointment, or "Aucun".
 */
export function CustomerAppointmentDates({ customerId, linkClassName }: CustomerAppointmentDatesProps) {
  const { t } = useTranslation();
  const dates = useAppointmentDates(customerId);

  function value(appointment: AppointmentDate | undefined) {
    if (!dates.isSuccess) {
      // Loading, or not available: the rest of the details stay useful.
      return t('customers.field.missing');
    }
    if (appointment === undefined) {
      return t('appointments.customerDates.none');
    }
    return (
      <Link to={savedAppointmentPath(appointment)} className={linkClassName}>
        {dateAndTime(t, inFrance(appointment.startsAt))}
      </Link>
    );
  }

  return (
    <>
      <div>
        <dt>{t('appointments.customerDates.next')}</dt>
        <dd>{value(dates.data?.next)}</dd>
      </div>
      <div>
        <dt>{t('appointments.customerDates.last')}</dt>
        <dd>{value(dates.data?.last)}</dd>
      </div>
    </>
  );
}
