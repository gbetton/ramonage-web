import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { nowInFrance } from '../../common/franceTime';
import { longDateText } from '../../common/dateText';
import styles from './AvailabilityCalendar.module.css';
import { MonthCalendar } from '../../ui/MonthCalendar';
import { customersBesideFreeSlots, periodProximity, type PeriodProximity } from './proximity';
import { useFreeDaysOfMonth, type FreePeriod } from './useFreeDays';
import { useNearness } from './useNearness';
import { addDays, parseIsoDate, sameDay, toIsoDate } from '../../common/week';

interface AvailabilityCalendarProps {
  /** Given to the chosen day, or to the first day of the month that can be chosen: where the focus goes on an error. */
  id: string;
  labelledBy: string;
  describedBy: string | undefined;
  invalid: boolean;
  /** The day chosen, "2026-12-10", or "" for none. */
  value: string;
  onChange: (date: string) => void;
  /** The appointment being changed, which does not take its own slot. */
  exceptId: string | undefined;
  /** The customer chosen, if any: the availability then shows the free slots near other appointments. */
  customerId: string | undefined;
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
}

/** The availability of a day that is worked, without proximity until a customer is chosen. */
interface DayState {
  morning: FreePeriod['availability'] | PeriodProximity;
  afternoon: FreePeriod['availability'] | PeriodProximity;
  full: boolean;
}

const SUNDAY = 0;

/**
 * The days of a month, to choose the day of an appointment: under each day, a bar for its morning and one for its
 * afternoon, green when free, orange when it already has appointments and gray when it has no free time left. Once a
 * customer is chosen, a bar is green when the half-day has a free slot near another appointment, and orange when it
 * has free slots but none near; a day with a near slot is circled in green. A day without free time is circled in
 * gray. A day that is not worked, a public holiday or an absence of the whole day, is a gray cell without bars, and can
 * still be chosen. Sundays cannot be chosen.
 */
export function AvailabilityCalendar({
  id,
  labelledBy,
  describedBy,
  invalid,
  value,
  onChange,
  exceptId,
  customerId,
  nearness,
}: AvailabilityCalendarProps) {
  const { t } = useTranslation();
  const chosen = parseIsoDate(value);
  const [month, setMonth] = useState(() => {
    const shown = chosen ?? nowInFrance();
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
  const freeDays = useFreeDaysOfMonth(month, exceptId).data;
  const today = nowInFrance();
  const dayCount = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
  const days = Array.from({ length: dayCount }, (_, index) => addDays(month, index));
  // A day gone by shows no availability: no visit is planned in the past.
  const isPast = (day: Date) => day < new Date(today.getFullYear(), today.getMonth(), today.getDate());
  const isShown = (day: Date) => day.getDay() !== SUNDAY && !isPast(day);
  // Only the roads that can change the colors: none for a day gone by, nor for a full half-day.
  const shownDates = new Set(days.filter(isShown).map(toIsoDate));
  const shownDays = (freeDays ?? []).filter(({ date }) => shownDates.has(date));
  // Nor for a day that is not worked, gray whatever its appointments.
  const workedDays = shownDays.filter(({ worked }) => worked);
  const others = customersBesideFreeSlots(workedDays);
  const isNear = useNearness(customerId, others, nearness);
  // Monday first: the days of the previous month are left blank.
  const blanks = (month.getDay() + 6) % 7;
  const isChosen = (day: Date) => chosen !== null && sameDay(day, chosen);
  // A Sunday cannot be chosen, unless it is the day of an appointment being changed.
  const isDisabled = (day: Date) => day.getDay() === SUNDAY && !isChosen(day);
  // Where the focus goes when the date is missing: the chosen day, or else the first one that can be chosen.
  const focusable = days.find(isChosen) ?? days.find((day) => !isDisabled(day));

  const isNotWorked = (day: Date) => shownDays.some(({ date, worked }) => !worked && date === toIsoDate(day));

  function stateOf(day: Date): DayState | undefined {
    const freeDay = workedDays.find(({ date }) => date === toIsoDate(day));
    if (freeDay === undefined) {
      return undefined;
    }
    const [morning, afternoon] = [freeDay.morning, freeDay.afternoon].map((period) =>
      isNear === undefined ? period.availability : periodProximity(period, isNear),
    ) as [DayState['morning'], DayState['afternoon']];
    return { morning, afternoon, full: morning === 'full' && afternoon === 'full' };
  }

  function availabilityText(day: Date, availability: DayState | undefined) {
    if (isNotWorked(day)) {
      return t('appointments.calendar.notWorked');
    }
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
      <MonthCalendar
        month={month}
        onMonthChange={setMonth}
        days={days}
        blanks={blanks}
        renderDay={(day) => {
          const isSunday = day.getDay() === SUNDAY;
          const availability = stateOf(day);
          const className = [
            styles.day,
            isChosen(day) ? styles.chosen : '',
            sameDay(day, today) ? styles.today : '',
            isNotWorked(day) ? styles.notWorked : '',
            availability?.full === true ? styles.full : '',
            availability?.morning === 'near' || availability?.afternoon === 'near' ? styles.near : '',
          ].join(' ');
          const label = isSunday
            ? t('appointments.calendar.closed', { date: longDateText(day) })
            : [longDateText(day), availabilityText(day, availability)].filter((text) => text !== '').join(' : ');
          return (
            <button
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
        }}
      />
    </div>
  );
}
