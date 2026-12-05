import type { CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import { sortName } from '../customer/customerText';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { AppointmentBlock } from './AppointmentBlock';
import { layOut } from './agendaLayout';
import { hoursText, shortWeekday, timeText, townOf } from './appointmentText';
import styles from './AppointmentsPage.module.css';
import type { Appointment } from './useAppointments';
import { addMinutes, sameDay } from './week';

/** The height of an hour of the grid, in pixels. */
const HOUR_HEIGHT = 52;

interface WeekGridProps {
  monday: Date;
  today: Date;
  appointments: readonly Appointment[];
  /** The working hours, once known: the grid shows their hours, with the break shaded. */
  workingHours: WorkingHours | undefined;
  selectedId: string | undefined;
  onSelect: (appointment: Appointment) => void;
}

/** The week as a grid: a column per day, an hour per row, each appointment as a block on its time slot. */
export function WeekGrid({ monday, today, appointments, workingHours, selectedId, onSelect }: WeekGridProps) {
  const { t } = useTranslation();
  const { days, columns, firstHour, lastHour, pause } = layOut(monday, appointments, workingHours);
  const top = (minutes: number) => ((minutes - firstHour * 60) / 60) * HOUR_HEIGHT;
  const hours = Array.from({ length: lastHour - firstHour }, (_, index) => firstHour + index);
  const gridStyle = { '--day-count': days.length, '--hour-height': `${String(HOUR_HEIGHT)}px` } as CSSProperties;

  return (
    <div style={gridStyle}>
      <div className={styles.days}>
        <div />
        {days.map((day) => {
          const isToday = sameDay(day, today);
          return (
            <div key={day.getTime()} className={isToday ? styles.today : styles.day}>
              {shortWeekday(day)}{' '}
              <span className={isToday ? styles.todayNumber : styles.dayNumber}>{day.getDate()}</span>
            </div>
          );
        })}
      </div>
      <div className={styles.body}>
        <div aria-hidden="true">
          {hours.map((hour) => (
            <div key={hour} className={styles.hour}>
              {hoursText(t, hour)}
            </div>
          ))}
        </div>
        {columns.map(({ day, placed }) => (
          <div key={day.getTime()} className={styles.column}>
            {hours.map((hour) => (
              <div key={hour} className={styles.slot} />
            ))}
            {pause !== null && (
              <div
                className={styles.pause}
                data-testid="pause"
                style={{ top: top(pause.start), height: ((pause.end - pause.start) / 60) * HOUR_HEIGHT }}
              />
            )}
            {placed.map(({ appointment, start, end, lane, lanes }) => {
              const startsAt = new Date(appointment.startsAt);
              const isSelected = appointment.id === selectedId;
              const time = t('appointments.timeRange', {
                start: timeText(t, startsAt),
                end: timeText(t, addMinutes(startsAt, appointment.durationMinutes)),
              });
              const width = 100 / lanes;
              return (
                <AppointmentBlock
                  key={appointment.id}
                  time={time}
                  name={sortName(appointment.customer)}
                  town={townOf(appointment.customer.address)}
                  selected={isSelected}
                  style={{
                    top: top(start),
                    height: Math.max(((end - start) / 60) * HOUR_HEIGHT, 0),
                    left: `calc(${String(width * lane)}% + 3px)`,
                    width: `calc(${String(width)}% - 6px)`,
                  }}
                  onClick={() => {
                    onSelect(appointment);
                  }}
                />
              );
            })}
          </div>
        ))}
      </div>
    </div>
  );
}
