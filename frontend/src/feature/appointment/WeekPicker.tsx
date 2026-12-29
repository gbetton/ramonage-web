import { useEffect, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { longDateText } from '../../common/dateText';
import { MonthCalendar } from '../../ui/MonthCalendar';
import styles from './WeekPicker.module.css';
import { addDays, mondayOf, sameDay } from '../../common/week';

interface WeekPickerProps {
  /** The Monday of the week shown. */
  monday: Date;
  today: Date;
  /** The day chosen last, if it is in the week shown. */
  active: Date | undefined;
  /** The text of the week shown, such as "14–19 déc.". */
  label: string;
  onPick: (day: Date) => void;
}

const SUNDAY = 0;

function firstOfMonth(date: Date): Date {
  return new Date(date.getFullYear(), date.getMonth(), 1);
}

/** The whole weeks, Monday to Sunday, that hold the days of the month. */
function weeksOf(month: Date): Date[] {
  const first = mondayOf(month);
  const last = addDays(mondayOf(new Date(month.getFullYear(), month.getMonth() + 1, 0)), 6);
  const days: Date[] = [];
  for (let day = first; day <= last; day = addDays(day, 1)) {
    days.push(day);
  }
  return days;
}

/**
 * The label of the week shown, as a button that opens the month under it, to go to the week of any day. The week shown
 * is highlighted, today is in bold and the day chosen is filled. Sundays cannot be chosen, as the agenda shows Monday to
 * Saturday. Choosing a day, or Escape, closes the month and gives the focus back to the label; a click outside closes it
 * too, leaving the focus where it was clicked.
 */
export function WeekPicker({ monday, today, active, label, onPick }: WeekPickerProps) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const [month, setMonth] = useState(() => firstOfMonth(monday));
  const root = useRef<HTMLDivElement>(null);
  const toggle = useRef<HTMLButtonElement>(null);
  const focused = useRef<HTMLButtonElement>(null);
  const dialogId = useId();
  // Where the focus goes when the month opens: the day chosen, or else the Monday of the week shown.
  const focusDay = active ?? monday;

  useEffect(() => {
    if (!open) {
      return undefined;
    }
    focused.current?.focus();
    function closeOutside(event: PointerEvent) {
      if (event.target instanceof Node && root.current?.contains(event.target) !== true) {
        setOpen(false);
      }
    }
    document.addEventListener('pointerdown', closeOutside);
    return () => {
      document.removeEventListener('pointerdown', closeOutside);
    };
  }, [open]);

  function close() {
    setOpen(false);
    toggle.current?.focus();
  }

  return (
    <div
      ref={root}
      className={styles.picker}
      onKeyDown={(event) => {
        if (event.key === 'Escape' && open) {
          event.stopPropagation();
          close();
        }
      }}
    >
      <button
        ref={toggle}
        type="button"
        className={open ? styles.openLabel : styles.label}
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-controls={open ? dialogId : undefined}
        title={t('appointments.pickDay')}
        onClick={() => {
          if (open) {
            setOpen(false);
          } else {
            setMonth(firstOfMonth(focusDay));
            setOpen(true);
          }
        }}
      >
        <CalendarIcon />
        <span aria-live="polite">{label}</span>
      </button>
      {open && (
        <div id={dialogId} role="dialog" aria-label={t('appointments.pickDay')} className={styles.popover}>
          <MonthCalendar
            month={month}
            onMonthChange={setMonth}
            days={weeksOf(month)}
            renderDay={(day) => {
              const isActive = active !== undefined && sameDay(day, active);
              const className = [
                styles.day,
                sameDay(mondayOf(day), monday) ? styles.shownWeek : '',
                day.getMonth() === month.getMonth() ? '' : styles.otherMonth,
                sameDay(day, today) ? styles.today : '',
                isActive ? styles.active : '',
              ].join(' ');
              return (
                <button
                  ref={sameDay(day, focusDay) ? focused : undefined}
                  type="button"
                  className={className}
                  disabled={day.getDay() === SUNDAY}
                  aria-pressed={isActive}
                  aria-current={sameDay(day, today) ? 'date' : undefined}
                  aria-label={longDateText(day)}
                  onClick={() => {
                    close();
                    onPick(day);
                  }}
                >
                  {day.getDate()}
                </button>
              );
            }}
          />
        </div>
      )}
    </div>
  );
}
