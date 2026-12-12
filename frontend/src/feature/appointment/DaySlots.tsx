import type { CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import { absenceAt, absencesOf } from '../absence/absenceSlots';
import { useAbsencesOfMonth } from '../absence/useAbsences';
import { sortName } from '../customer/customerText';
import { distanceText } from '../location/distanceText';
import { useDistances } from '../location/useDistances';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { dayTitle, hoursText, townOf, travelTimeText } from './appointmentText';
import styles from './DaySlots.module.css';
import { daySegments, type DaySegment } from './daySegments';
import { nearSlots } from './proximity';
import { useAppointmentsOfMonth } from './useAppointments';
import { useNearness } from './useNearness';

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
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
}

/**
 * The chosen day as a column, like a day of the agenda: each free slot of 30 minutes sets the start when clicked; it
 * is green, or once a customer is chosen, green only when near another appointment of its half-day and pale orange
 * otherwise. A free slot during an absence is gray, with the text of the absence, and can still be chosen. Each
 * appointment is an orange block with its customer and town, and the road to the customer chosen; the times outside
 * the working hours are gray.
 */
export function DaySlots({ day, workingHours, start, onPick, exceptId, customerId, nearness }: DaySlotsProps) {
  const { t } = useTranslation();
  const firstOfMonth = new Date(day.getFullYear(), day.getMonth(), 1);
  const appointments = useAppointmentsOfMonth(firstOfMonth);
  // Until the absences are known, or if they cannot be, the slots are shown without them: they stay bookable.
  const dayAbsences = absencesOf(day, useAbsencesOfMonth(firstOfMonth).data ?? []);
  const segments = appointments.isSuccess ? daySegments(day, workingHours, appointments.data, exceptId) : [];
  const others = segments.flatMap((segment) =>
    segment.kind === 'appointment' ? [segment.appointment.customer.id] : [],
  );
  const distances = useDistances(customerId, others);
  const isNear = useNearness(customerId, others, nearness);
  // Without proximity, every free slot is shown as near: green, as before a customer is chosen.
  const near = isNear === undefined ? undefined : nearSlots(segments, workingHours, isNear);
  // The distance until the settings are known, as on a new instance.
  const travel = usePlanningSettings().data?.travel ?? 'distance';
  const time = (minutes: number) => hoursText(t, Math.floor(minutes / 60), minutes % 60);

  function cell(segment: DaySegment) {
    switch (segment.kind) {
      case 'free': {
        const absence = absenceAt(dayAbsences, segment.start);
        if (absence !== undefined) {
          const text =
            absence.text === undefined
              ? t('appointments.daySlots.absent')
              : t('appointments.daySlots.absentWith', { text: absence.text });
          return (
            <button
              type="button"
              className={`${styles.absent} ${segment.time === start ? styles.chosen : ''}`}
              aria-pressed={segment.time === start}
              aria-label={t('appointments.daySlots.pickAbsent', { time: time(segment.start), absence: text })}
              onClick={() => {
                onPick(segment.time);
              }}
            >
              {text}
            </button>
          );
        }
        const isFar = near !== undefined && !near.has(segment.start);
        return (
          <button
            type="button"
            className={`${isFar ? styles.far : styles.free} ${segment.time === start ? styles.chosen : ''}`}
            aria-pressed={segment.time === start}
            aria-label={t(
              isFar || near === undefined ? 'appointments.daySlots.pick' : 'appointments.daySlots.pickNear',
              {
                time: time(segment.start),
              },
            )}
            onClick={() => {
              onPick(segment.time);
            }}
          >
            {t('appointments.daySlots.free')}
          </button>
        );
      }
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
