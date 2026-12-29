import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { components } from '../../api/schema';
import { longDateText } from '../../common/dateText';
import { addDays, parseIsoDate, toIsoDate } from '../../common/week';
import { MonthCalendar } from '../../ui/MonthCalendar';
import styles from './SlotCalendar.module.css';

type SpaceFreeDay = components['schemas']['SpaceFreeDay'];

interface SlotCalendarProps {
  /** The days that can be asked for, in order. */
  days: readonly SpaceFreeDay[];
  /** The day chosen, "2027-01-14". */
  value: string;
  onChange: (date: string) => void;
}

const firstOfMonth = (day: Date) => new Date(day.getFullYear(), day.getMonth(), 1);

/** The days of a month, those without a free slot struck through: they can be chosen too, to read that they have none. */
export function SlotCalendar({ days, value, onChange }: SlotCalendarProps) {
  const { t } = useTranslation();
  const [month, setMonth] = useState(() => firstOfMonth(parseIsoDate(value) ?? new Date()));
  // Another day chosen outside the calendar, as for other services, shows its month.
  const [shownValue, setShownValue] = useState(value);
  if (value !== shownValue) {
    setShownValue(value);
    setMonth(firstOfMonth(parseIsoDate(value) ?? month));
  }
  const byDate = new Map(days.map((day) => [day.date, day]));
  const dayCount = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
  const first = parseIsoDate(days[0]?.date);
  const last = parseIsoDate(days.at(-1)?.date);
  return (
    <div role="group" aria-label={t('customerSpace.request.dayQuestion')} className={styles.calendar}>
      <MonthCalendar
        month={month}
        onMonthChange={setMonth}
        hasPrevious={first !== null && month > first}
        hasNext={last !== null && new Date(month.getFullYear(), month.getMonth() + 1, 1) <= last}
        days={Array.from({ length: dayCount }, (_, index) => addDays(month, index))}
        // Monday first: the days of the previous month are left blank.
        blanks={(month.getDay() + 6) % 7}
        renderDay={(day) => {
          const date = toIsoDate(day);
          const freeDay = byDate.get(date);
          const isFree = freeDay !== undefined && freeDay.starts.length > 0;
          const text = longDateText(day);
          return (
            <button
              type="button"
              className={`${styles.day} ${isFree ? styles.free : ''} ${freeDay !== undefined && !isFree ? styles.full : ''} ${date === value ? styles.chosen : ''}`}
              disabled={freeDay === undefined}
              aria-pressed={date === value}
              aria-label={freeDay === undefined || isFree ? text : t('customerSpace.request.fullDay', { date: text })}
              onClick={() => {
                onChange(date);
              }}
            >
              {day.getDate()}
            </button>
          );
        }}
      />
    </div>
  );
}
