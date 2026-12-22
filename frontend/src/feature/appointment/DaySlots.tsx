import type { CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import hidden from '../../ui/VisuallyHidden.module.css';
import { absenceAt, absencesOf } from '../absence/absenceSlots';
import { useAbsencesOfMonth } from '../absence/useAbsences';
import { sortName } from '../customer/customerText';
import { useDistances } from '../location/useDistances';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { dayTitle, hoursText, roadText, townOf } from './appointmentText';
import styles from './DaySlots.module.css';
import { daySegments, type DaySegment } from './daySegments';
import { customersBesideFreeSlots, nearSlots } from './proximity';
import { useAppointmentsOfMonth, useTravelsToNext } from './useAppointments';
import { useNearness } from './useNearness';
import { mondayOf, sameDay } from './week';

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
  /** The customer chosen, if any: each appointment next to a free slot shows the road to it. */
  customerId: string | undefined;
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
}

/**
 * The chosen day as a column, like a day of the agenda: each free slot of 30 minutes sets the start when clicked; it
 * is green, or once a customer is chosen, green only when near another appointment of its half-day and pale orange
 * otherwise. A free slot during an absence is gray, with the text of the absence, and can still be chosen. Each
 * appointment is an orange block with its customer and town, the road to the next appointment of the day, and when a
 * free slot is just before or after it, the road to the customer chosen; the times outside the working hours are gray.
 */
export function DaySlots({ day, workingHours, start, onPick, exceptId, customerId, nearness }: DaySlotsProps) {
  const { t } = useTranslation();
  const firstOfMonth = new Date(day.getFullYear(), day.getMonth(), 1);
  const appointments = useAppointmentsOfMonth(firstOfMonth);
  // Until the absences are known, or if they cannot be, the slots are shown without them: they stay bookable.
  const dayAbsences = absencesOf(day, useAbsencesOfMonth(firstOfMonth).data ?? []);
  const segments = appointments.isSuccess ? daySegments(day, workingHours, appointments.data, exceptId) : [];
  // Only the roads a free slot or an appointment next to one shows or needs.
  const others = [...new Set(customersBesideFreeSlots(segments, workingHours))];
  const distances = useDistances(customerId, others);
  // The same exact roads as shown: one request for both.
  const isNear = useNearness(customerId, others, nearness, true);
  const travelsToNext = useTravelsToNext(mondayOf(day)).data;
  // The appointments of the day in their order, the one being changed included, as the roads to the next one were
  // measured with it.
  const ofDay = (appointments.data ?? [])
    .filter((appointment) => sameDay(new Date(appointment.startsAt), day))
    .sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt) || a.id.localeCompare(b.id));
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
        const { appointment } = segment;
        const name = sortName(appointment.customer);
        const town = townOf(appointment.customer.address);
        // The road to the appointment being changed leads to a slot shown free: none rather than a wrong one.
        const followedByChanged = ofDay[ofDay.findIndex(({ id }) => id === appointment.id) + 1]?.id === exceptId;
        const next = followedByChanged ? undefined : travelsToNext?.get(appointment.id);
        const toNext = next && (
          <>
            {' '}
            <span className={styles.toNext} aria-hidden="true">
              {t('appointments.daySlots.toNext', { road: roadText(t, travel, next) })}
            </span>
            <span className={hidden.visuallyHidden}>
              {t('appointments.travelToNext', { travel: roadText(t, travel, next) })}
            </span>
          </>
        );
        const road = nextToFree(segment) ? distances.data?.get(appointment.customer.id) : undefined;
        const toCustomer = road !== undefined && (
          <>
            <span className={styles.toCustomer} aria-hidden="true">
              {t('appointments.daySlots.toCustomer', { road: roadText(t, travel, road) })}
            </span>
            <span className={hidden.visuallyHidden}>
              {t('appointments.daySlots.toCustomerText', { road: roadText(t, travel, road) })}
            </span>
          </>
        );
        const minutes = segment.end - segment.start;
        // Half an hour has room for one line; an hour, for the town on a line of its own; longer, for the times too.
        return minutes > 30 ? (
          <div className={styles.busy}>
            <span className={styles.busyLine}>
              <span className={styles.busyName}>{name}</span>
              {toCustomer}
            </span>
            <span className={styles.busyLine}>
              <span className={styles.busyName}>
                {town}
                {toNext}
              </span>
            </span>
            {minutes > 60 && (
              <span className={styles.busyTime}>
                {t('appointments.timeRange', { start: time(segment.start), end: time(segment.end) })}
              </span>
            )}
          </div>
        ) : (
          <div className={styles.busy}>
            <span className={styles.busyLine}>
              <span className={styles.busyName}>
                {t('appointments.daySlots.busy', { name, town })}
                {toNext}
              </span>
              {toCustomer}
            </span>
          </div>
        );
      }
      default:
        return <div className={styles.off}>{t(`appointments.daySlots.${segment.kind}`)}</div>;
    }
  }

  /** Whether a free slot, during an absence or not, is just before or after the appointment. */
  function nextToFree(segment: DaySegment): boolean {
    const index = segments.indexOf(segment);
    return segments[index - 1]?.kind === 'free' || segments[index + 1]?.kind === 'free';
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
