import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { Tags } from '../../ui/Tags';
import styles from './NextAppointment.module.css';
import type { SpaceCustomer } from './useSpaceCustomer';
import { calendarPage, visitText } from './visitText';

interface NextAppointmentProps {
  appointment: SpaceCustomer['nextAppointment'];
  address: string;
}

/** When and where the next visit takes place, and what for, on the dark band, or that none is planned. */
export function NextAppointment({ appointment, address }: NextAppointmentProps) {
  const { t } = useTranslation();
  const titleId = useId();
  const startsAt = appointment === undefined ? undefined : new Date(appointment.startsAt);
  return (
    <section className={styles.appointment} aria-labelledby={titleId}>
      {startsAt !== undefined && <CalendarPage date={startsAt} />}
      <div className={styles.text}>
        <h2 id={titleId} className={styles.title}>
          {t('appointments.customerDates.next')}
        </h2>
        {appointment === undefined || startsAt === undefined ? (
          <p className={styles.none}>{t('customerSpace.noNextAppointment')}</p>
        ) : (
          <>
            <p className={styles.date}>{visitText(t, startsAt)}</p>
            <Tags labels={appointment.services.map((kind) => t(`services.${kind}.name`))} tone="dark" />
            <p className={styles.address}>{address}</p>
          </>
        )}
      </div>
    </section>
  );
}

/** Decorative: the text beside it says the same day in full. */
function CalendarPage({ date }: { date: Date }) {
  const { month, day } = calendarPage(date);
  return (
    <div className={styles.calendarPage} aria-hidden="true">
      <div className={styles.month}>{month}</div>
      <div className={styles.day}>{day}</div>
    </div>
  );
}
