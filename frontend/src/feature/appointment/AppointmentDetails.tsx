import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { inFrance } from '../../common/franceTime';
import buttons from '../../ui/Button.module.css';
import header from '../../ui/DetailsHeader.module.css';
import { customerPath } from '../customer/customerPaths';
import { fullName } from '../customer/customerText';
import { dayTitle, timeText } from '../../common/dateText';
import { durationText } from './appointmentText';
import styles from './AppointmentsPage.module.css';
import type { Appointment } from './useAppointments';
import { addMinutes } from '../../common/week';

interface AppointmentDetailsProps {
  appointment: Appointment;
  onEdit: () => void;
  onDelete: () => void;
  onClose: () => void;
}

/** The appointment selected, next to the agenda: when, the services, the customer and how to reach them, the notes, with a button that closes them. */
export function AppointmentDetails({ appointment, onEdit, onDelete, onClose }: AppointmentDetailsProps) {
  const { t } = useTranslation();
  const startsAt = inFrance(appointment.startsAt);
  const { customer } = appointment;
  return (
    <section className={styles.details} aria-labelledby="appointment-details-title">
      <div className={header.header}>
        <div className={header.actions}>
          <button type="button" className={buttons.dark} onClick={onEdit}>
            {t('appointments.edit')}
          </button>
          <button type="button" className={buttons.dangerOutline} onClick={onDelete}>
            {t('appointments.delete')}
          </button>
        </div>
        <div className={header.titleRow}>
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
            <h2 id="appointment-details-title" className={header.title}>
              <Link to={customerPath(customer.id)} className={styles.customerLink}>
                {fullName(customer)}
              </Link>
            </h2>
          </div>
          <button
            type="button"
            className={header.close}
            aria-label={t('appointments.closeDetails', { name: fullName(customer) })}
            onClick={onClose}
          >
            <span aria-hidden="true">{t('dialog.closeSymbol')}</span>
          </button>
        </div>
      </div>
      <dl className={styles.fields}>
        <div>
          <dt>{t('appointments.field.duration')}</dt>
          <dd>{durationText(t, appointment.durationMinutes)}</dd>
        </div>
        <div>
          <dt>{t('appointments.field.services')}</dt>
          <dd>{appointment.services.map((kind) => t(`services.${kind}.name`)).join(', ')}</dd>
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
    </section>
  );
}
