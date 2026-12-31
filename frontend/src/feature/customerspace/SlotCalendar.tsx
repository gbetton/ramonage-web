import { useTranslation } from 'react-i18next';
import type { components } from '../../api/schema';
import { longDateText } from '../../common/dateText';
import { addDays, parseIsoDate, toIsoDate } from '../../common/week';
import { MonthCalendar } from '../../ui/MonthCalendar';
import spinner from '../../ui/Spinner.module.css';
import styles from './SlotCalendar.module.css';
import { monthOf } from './useAppointmentRequest';

type SpaceFreeDay = components['schemas']['SpaceFreeDay'];

interface SlotCalendarProps {
  /** The first and the last day that can be asked for, "2027-01-14". */
  firstDay: string;
  lastDay: string;
  /** The month shown, "2027-01". */
  month: string;
  onMonthChange: (month: string) => void;
  /** The days known, those of the month shown included, unless it is loading. */
  days: readonly SpaceFreeDay[];
  /** Whether the free slots are being looked for: no day can then be chosen. */
  loading: boolean;
  /** The day chosen, "2027-01-14". */
  value: string;
  onChange: (date: string) => void;
}

/** The days of a month, those without a free slot struck through: they can be chosen too, to read that they have none. */
export function SlotCalendar({
  firstDay,
  lastDay,
  month: shownMonth,
  onMonthChange,
  days,
  loading,
  value,
  onChange,
}: SlotCalendarProps) {
  const { t } = useTranslation();
  const month = parseIsoDate(`${shownMonth}-01`) ?? new Date();
  const byDate = new Map(loading ? [] : days.map((day) => [day.date, day]));
  const dayCount = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
  return (
    <div role="group" aria-label={t('customerSpace.request.dayQuestion')} className={styles.calendar}>
      <MonthCalendar
        month={month}
        onMonthChange={(changed) => {
          onMonthChange(monthOf(toIsoDate(changed)));
        }}
        hasPrevious={shownMonth > monthOf(firstDay)}
        hasNext={shownMonth < monthOf(lastDay)}
        notice={
          loading && (
            <p role="status" className={styles.loading}>
              <span className={spinner.spinner} aria-hidden="true" />
              {t('customerSpace.request.searching')}
            </p>
          )
        }
        days={Array.from({ length: dayCount }, (_, index) => addDays(month, index))}
        // Monday first: the days of the previous month are left blank.
        blanks={(month.getDay() + 6) % 7}
        renderDay={(day) => {
          const date = toIsoDate(day);
          const freeDay = byDate.get(date);
          const isFree = freeDay !== undefined && freeDay.slots.length > 0;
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
