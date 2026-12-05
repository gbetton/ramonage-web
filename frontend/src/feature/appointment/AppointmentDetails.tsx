import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import buttons from '../../ui/Button.module.css';
import { customerPath } from '../customer/customerPaths';
import { fullName } from '../customer/customerText';
import { dayTitle, durationText, timeText } from './appointmentText';
import styles from './AppointmentsPage.module.css';
import type { Appointment } from './useAppointments';
import { addMinutes } from './week';

interface AppointmentDetailsProps {
  appointment: Appointment;
  onEdit: () => void;
  onDelete: () => void;
}

/** The appointment selected, next to the agenda: when, the customer and how to reach them, the notes. */
export function AppointmentDetails({ appointment, onEdit, onDelete }: AppointmentDetailsProps) {
  const { t } = useTranslation();
  const startsAt = new Date(appointment.startsAt);
  const { customer } = appointment;
  return (
    <section className={styles.details} aria-labelledby="appointment-details-title">
      <div>
        <p className={styles.when}>
          {t('appointments.when', {
            day: dayTitle(startsAt),
            time: t('appointments.timeRange', {
              start: timeText(t, startsAt),
              end: timeText(t, addMinutes(startsAt, appointment.durationMinutes)),
            }),
          })}
        </p>
        <h2 id="appointment-details-title" className={styles.detailsTitle}>
          <Link to={customerPath(customer.id)} className={styles.customerLink}>
            {fullName(customer)}
          </Link>
        </h2>
      </div>
      <dl className={styles.fields}>
        <div>
          <dt>{t('appointments.field.duration')}</dt>
          <dd>{durationText(t, appointment.durationMinutes)}</dd>
        </div>
        <div>
          <dt>{t('appointments.field.phone')}</dt>
          <dd>{customer.phone}</dd>
        </div>
        <div>
          <dt>{t('appointments.field.address')}</dt>
          <dd>{customer.address}</dd>
        </div>
        {appointment.notes !== undefined && (
          <div>
            <dt>{t('appointments.field.notes')}</dt>
            <dd className={styles.notes}>{appointment.notes}</dd>
          </div>
        )}
      </dl>
      <div className={styles.actions}>
        <button type="button" className={buttons.dark} onClick={onEdit}>
          {t('appointments.edit')}
        </button>
        <button type="button" className={buttons.dangerOutline} onClick={onDelete}>
          {t('appointments.delete')}
        </button>
      </div>
    </section>
  );
}
