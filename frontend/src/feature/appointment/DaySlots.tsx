import type { CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import { sortName } from '../customer/customerText';
import { distanceText } from '../location/distanceText';
import { useDistances } from '../location/useDistances';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { dayTitle, hoursText, townOf, travelTimeText } from './appointmentText';
import styles from './DaySlots.module.css';
import { daySegments, type DaySegment } from './daySegments';
import { useAppointmentsOfMonth } from './useAppointments';

/** The height of 30 minutes, in pixels. */
const SLOT_HEIGHT = 26;

interface DaySlotsProps {
  day: Date;
  workingHours: WorkingHours;
  /** The start chosen, "09:30", highlighted. */
  start: string;
  onPick: (time: string) => void;
  /** The appointment being changed, which does not take its own slot. */
  exceptId: string | undefined;
  /** The customer chosen, if any: each appointment of another customer shows the road to it. */
  customerId: string | undefined;
}

/**
 * The chosen day as a column, like a day of the agenda: each free slot of 30 minutes, in green, sets the start when
 * clicked; each appointment is an orange block with its customer and town, and the road to the customer chosen; the
 * times outside the working hours are gray.
 */
export function DaySlots({ day, workingHours, start, onPick, exceptId, customerId }: DaySlotsProps) {
  const { t } = useTranslation();
  const appointments = useAppointmentsOfMonth(new Date(day.getFullYear(), day.getMonth(), 1));
  const segments = appointments.isSuccess ? daySegments(day, workingHours, appointments.data, exceptId) : [];
  const distances = useDistances(
    customerId,
    segments.flatMap((segment) => (segment.kind === 'appointment' ? [segment.appointment.customer.id] : [])),
  );
  // The distance until the settings are known, as on a new instance.
  const travel = usePlanningSettings().data?.travel ?? 'distance';
  const time = (minutes: number) => hoursText(t, Math.floor(minutes / 60), minutes % 60);

  function cell(segment: DaySegment) {
    switch (segment.kind) {
      case 'free':
        return (
          <button
            type="button"
            className={segment.time === start ? styles.chosen : styles.free}
            aria-pressed={segment.time === start}
            aria-label={t('appointments.daySlots.pick', { time: time(segment.start) })}
            onClick={() => {
              onPick(segment.time);
            }}
          >
            {t('appointments.daySlots.free')}
          </button>
        );
      case 'appointment': {
        const road = distances.data?.get(segment.appointment.customer.id);
        return (
          <div className={styles.busy}>
            <span className={styles.busyLine}>
              <span className={styles.busyName}>
                {t('appointments.daySlots.busy', {
                  name: sortName(segment.appointment.customer),
                  town: townOf(segment.appointment.customer.address),
                })}
              </span>
              {road !== undefined && (
                <span className={styles.distance}>
                  {t('appointments.daySlots.distance', {
                    distance: travel === 'time' ? travelTimeText(t, road.seconds) : distanceText(t, road.meters),
                  })}
                </span>
              )}
            </span>
            {segment.end - segment.start > 30 && (
              <span className={styles.busyTime}>
                {t('appointments.timeRange', { start: time(segment.start), end: time(segment.end) })}
              </span>
            )}
          </div>
        );
      }
      default:
        return <div className={styles.off}>{t(`appointments.daySlots.${segment.kind}`)}</div>;
    }
  }

  return (
    <div className={styles.day}>
      <h3 className={styles.title}>{dayTitle(day)}</h3>
      {appointments.isSuccess && (
        <ul className={styles.segments}>
          {segments.map((segment) => (
            <li
              key={segment.start}
              className={styles.segment}
              style={{ '--height': `${String(((segment.end - segment.start) / 30) * SLOT_HEIGHT)}px` } as CSSProperties}
            >
              <span className={styles.time}>{time(segment.start)}</span>
              {cell(segment)}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
