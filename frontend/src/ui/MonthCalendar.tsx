import { Fragment, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { monthText, shortWeekday } from '../common/dateText';
import styles from './MonthCalendar.module.css';
import { addDays, mondayOf } from '../common/week';

interface MonthCalendarProps {
  /** The first day of the month shown. */
  month: Date;
  onMonthChange: (month: Date) => void;
  /** Whether there is something to show before and after the month: always, by default. */
  hasPrevious?: boolean;
  hasNext?: boolean;
  /** Shown between the name of the month and its days, such as while they load. */
  notice?: ReactNode;
  /** The days to show, in order from the first cell of the grid, each drawn by renderDay. */
  days: readonly Date[];
  /** How many cells are left blank before the first day: the days of the week before it that are not shown. */
  blanks?: number;
  renderDay: (day: Date) => ReactNode;
}

/** A month, Monday first: its name between the buttons of the previous and the next month, then a grid of its days. */
export function MonthCalendar({
  month,
  onMonthChange,
  hasPrevious = true,
  hasNext = true,
  notice,
  days,
  blanks = 0,
  renderDay,
}: MonthCalendarProps) {
  const { t } = useTranslation();
  const weekdays = Array.from({ length: 7 }, (_, index) => shortWeekday(addDays(mondayOf(month), index)));
  return (
    <>
      <div className={styles.header}>
        <button
          type="button"
          className={styles.monthButton}
          aria-label={t('appointments.calendar.previousMonth')}
          disabled={!hasPrevious}
          onClick={() => {
            onMonthChange(new Date(month.getFullYear(), month.getMonth() - 1, 1));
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
          disabled={!hasNext}
          onClick={() => {
            onMonthChange(new Date(month.getFullYear(), month.getMonth() + 1, 1));
          }}
        >
          {t('appointments.calendar.nextSymbol')}
        </button>
      </div>
      {notice}
      <div className={styles.grid}>
        {weekdays.map((weekday) => (
          <span key={weekday} className={styles.weekday} aria-hidden="true">
            {weekday}
          </span>
        ))}
        {Array.from({ length: blanks }, (_, index) => (
          <span key={`blank-${String(index)}`} />
        ))}
        {days.map((day) => (
          <Fragment key={day.getTime()}>{renderDay(day)}</Fragment>
        ))}
      </div>
    </>
  );
}
