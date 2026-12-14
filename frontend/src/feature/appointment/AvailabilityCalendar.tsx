import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { longDateText, monthText, shortWeekday } from './appointmentText';
import styles from './AvailabilityCalendar.module.css';
import { dayAvailability, type PeriodAvailability } from './availability';
import { daySegments } from './daySegments';
import { customersBesideFreeSlots, periodsProximity, type PeriodProximity } from './proximity';
import { useAppointmentsOfMonth } from './useAppointments';
import { useNearness } from './useNearness';
import { addDays, mondayOf, parseIsoDate, sameDay, toIsoDate } from './week';

interface AvailabilityCalendarProps {
  /** Given to the chosen day, or to the first day of the month that can be chosen: where the focus goes on an error. */
  id: string;
  labelledBy: string;
  describedBy: string | undefined;
  invalid: boolean;
  /** The day chosen, "2026-12-10", or "" for none. */
  value: string;
  onChange: (date: string) => void;
  workingHours: WorkingHours | undefined;
  /** The appointment being changed, which does not take its own slot. */
  exceptId: string | undefined;
  /** The customer chosen, if any: the availability then shows the free slots near other appointments. */
  customerId: string | undefined;
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
}

/** The availability of a day, without proximity until a customer is chosen. */
interface DayState {
  morning: PeriodAvailability | PeriodProximity;
  afternoon: PeriodAvailability | PeriodProximity;
  full: boolean;
}

const SUNDAY = 0;

/**
 * The days of a month, to choose the day of an appointment: under each day, a bar for its morning and one for its
 * afternoon, green when free, orange when it already has appointments and gray when it has no free time left. Once a
 * customer is chosen, a bar is green when the half-day has a free slot near another appointment, and orange when it
 * has free slots but none near; a day with a near slot is circled in green. A day without free time is circled in
 * gray. Sundays cannot be chosen.
 */
export function AvailabilityCalendar({
  id,
  labelledBy,
  describedBy,
  invalid,
  value,
  onChange,
  workingHours,
  exceptId,
  customerId,
  nearness,
}: AvailabilityCalendarProps) {
  const { t } = useTranslation();
  const chosen = parseIsoDate(value);
  const [month, setMonth] = useState(() => {
    const shown = chosen ?? new Date();
    return new Date(shown.getFullYear(), shown.getMonth(), 1);
  });
  // A day chosen outside the calendar, such as a suggested slot in another month, shows its month.
  const [shownValue, setShownValue] = useState(value);
  if (value !== shownValue) {
    setShownValue(value);
    if (chosen !== null && (chosen.getFullYear() !== month.getFullYear() || chosen.getMonth() !== month.getMonth())) {
      setMonth(new Date(chosen.getFullYear(), chosen.getMonth(), 1));
    }
  }
  const appointments = useAppointmentsOfMonth(month);
  const today = new Date();
  const dayCount = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
  const days = Array.from({ length: dayCount }, (_, index) => addDays(month, index));
  // A day gone by shows no availability: no visit is planned in the past.
  const isPast = (day: Date) => day < new Date(today.getFullYear(), today.getMonth(), today.getDate());
  const isShown = (day: Date) => day.getDay() !== SUNDAY && !isPast(day);
  // Only the roads that can change the colors: none for a day gone by, nor for a full half-day.
  const others =
    workingHours === undefined || !appointments.isSuccess
      ? []
      : days
          .filter(isShown)
          .flatMap((day) =>
            customersBesideFreeSlots(daySegments(day, workingHours, appointments.data, exceptId), workingHours),
          );
  const isNear = useNearness(customerId, others, nearness);
  // Monday first: the days of the previous month are left blank.
  const blanks = (month.getDay() + 6) % 7;
  const weekdays = Array.from({ length: 7 }, (_, index) => shortWeekday(addDays(mondayOf(month), index)));
  const isChosen = (day: Date) => chosen !== null && sameDay(day, chosen);
  // A Sunday cannot be chosen, unless it is the day of an appointment being changed.
  const isDisabled = (day: Date) => day.getDay() === SUNDAY && !isChosen(day);
  // Where the focus goes when the date is missing: the chosen day, or else the first one that can be chosen.
  const focusable = days.find(isChosen) ?? days.find((day) => !isDisabled(day));

  function stateOf(day: Date): DayState | undefined {
    if (!isShown(day) || workingHours === undefined || !appointments.isSuccess) {
      return undefined;
    }
    if (isNear === undefined) {
      return dayAvailability(day, workingHours, appointments.data, exceptId);
    }
    const proximity = periodsProximity(
      daySegments(day, workingHours, appointments.data, exceptId),
      workingHours,
      isNear,
    );
    return { ...proximity, full: proximity.morning === 'full' && proximity.afternoon === 'full' };
  }

  function availabilityText(availability: DayState | undefined) {
    if (availability === undefined) {
      return '';
    }
    if (availability.full) {
      return t('appointments.calendar.full');
    }
    return t('appointments.calendar.periods', {
      morning: t(`appointments.calendar.morning.${availability.morning}`),
      afternoon: t(`appointments.calendar.afternoon.${availability.afternoon}`),
    });
  }

  return (
    <div
      role="group"
      aria-labelledby={labelledBy}
      aria-describedby={describedBy}
      className={invalid ? styles.invalidCalendar : styles.calendar}
    >
      <div className={styles.header}>
        <button
          type="button"
          className={styles.monthButton}
          aria-label={t('appointments.calendar.previousMonth')}
          onClick={() => {
            setMonth(new Date(month.getFullYear(), month.getMonth() - 1, 1));
          }}
        >
          {t('appointments.calendar.previousSymbol')}
        </button>
        <span className={styles.month} aria-live="polite">
          {monthText(month)}
        </span>
        <button
          type="button"
          className={styles.monthButton}
          aria-label={t('appointments.calendar.nextMonth')}
          onClick={() => {
            setMonth(new Date(month.getFullYear(), month.getMonth() + 1, 1));
          }}
        >
          {t('appointments.calendar.nextSymbol')}
        </button>
      </div>
      <div className={styles.grid}>
        {weekdays.map((weekday) => (
          <span key={weekday} className={styles.weekday} aria-hidden="true">
            {weekday}
          </span>
        ))}
        {Array.from({ length: blanks }, (_, index) => (
          <span key={`blank-${String(index)}`} />
        ))}
        {days.map((day) => {
          const isSunday = day.getDay() === SUNDAY;
          const availability = stateOf(day);
          const className = [
            styles.day,
            isChosen(day) ? styles.chosen : '',
            sameDay(day, today) ? styles.today : '',
            availability?.full === true ? styles.full : '',
            availability?.morning === 'near' || availability?.afternoon === 'near' ? styles.near : '',
          ].join(' ');
          const label = isSunday
            ? t('appointments.calendar.closed', { date: longDateText(day) })
            : [longDateText(day), availabilityText(availability)].filter((text) => text !== '').join(' : ');
          return (
            <button
              key={day.getDate()}
              type="button"
              id={day === focusable ? id : undefined}
              className={className}
              disabled={isDisabled(day)}
              aria-pressed={isChosen(day)}
              aria-label={label}
              onClick={() => {
                onChange(toIsoDate(day));
              }}
            >
              <span className={styles.number}>{day.getDate()}</span>
              {availability !== undefined && !availability.full && (
                <span className={styles.bars} aria-hidden="true">
                  <span className={styles[`${availability.morning}Bar`]} />
                  <span className={styles[`${availability.afternoon}Bar`]} />
                </span>
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}
