import { useEffect, useState, type CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { inFrance } from '../../common/franceTime';
import { MapIcon } from '../../ui/MapIcon';
import skeleton from '../../ui/Skeleton.module.css';
import { absencesOf } from '../absence/absenceSlots';
import type { Absence } from '../absence/useAbsences';
import { sortName } from '../customer/customerText';
import { routePath } from '../route/routePaths';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { toMinutes } from '../workinghours/workingHours';
import { AppointmentBlock } from './AppointmentBlock';
import { freeHalfHours, HALF_HOUR, layOut, type Placeable } from './agendaLayout';
import { hoursText, longDateText, shortWeekday, timeText } from '../../common/dateText';
import { townOf } from './appointmentText';
import styles from './AppointmentsPage.module.css';
import type { Appointment } from './useAppointments';
import { addMinutes, sameDay, toIsoDate } from '../../common/week';

/** The height of an hour of the grid, in pixels: half of it holds the three lines of an appointment of 30 minutes. */
const HOUR_HEIGHT = 104;

/** The outlines shown while the appointments load: for each day from Monday, hours after the first one of the grid. */
const LOADING_BLOCKS: readonly (readonly number[])[] = [[1, 5], [3], [0, 5], [2], [4], []];

/** A slot that a customer asks for, shown among the appointments. */
export interface AskedSlot extends Placeable {
  /** The customer, as the agenda shows them. */
  name: string;
  /** What shows under the name. */
  text: string;
  /** Whether it is the one chosen by the administrator. */
  chosen: boolean;
}

interface WeekGridProps {
  monday: Date;
  today: Date;
  /** The day chosen in the calendar of the week, circled, if any. */
  activeDay: Date | undefined;
  appointments: readonly Appointment[];
  /** Whether the appointments are still being loaded: outlines are shown in their place. */
  loading: boolean;
  /** The absences of the week: each a gray band, under the appointments, that leaves its half hours bookable. */
  absences: readonly Absence[];
  /** The working hours, once known: the grid shows their hours, with the break shaded. */
  workingHours: WorkingHours | undefined;
  /** The distance or driving time from each appointment to the next one of its day, by appointment id, when known. */
  travels: ReadonlyMap<string, string>;
  selectedId?: string | undefined;
  /** Without it, the appointments are only shown. */
  onSelect?: (appointment: Appointment) => void;
  /**
   * Free half hours chosen, one or several in a row, to add an appointment over them. Without it, the grid only shows
   * the week: nothing can be added, and the days do not lead to their routes.
   */
  onPickSlot?: (start: Date, end: Date) => void;
  /** The slots of a request to answer, with the appointments just before and after the one chosen. */
  request?: {
    slots: readonly AskedSlot[];
    near: ReadonlySet<string>;
    onChoose: (slotId: string) => void;
    /** The only day of the week shown on a phone, from 0 for Monday. */
    phoneDay: number;
  };
}

const NO_SLOTS: readonly AskedSlot[] = [];

function isAsked(item: Appointment | AskedSlot): item is AskedSlot {
  return 'chosen' in item;
}

/** The half hours being chosen, while the pointer is held: in minutes of the day, from the first one pressed. */
interface Selection {
  day: Date;
  free: readonly number[];
  anchor: number;
  current: number;
}

/**
 * The week as a grid: a column per day, an hour per row, each appointment as a block on its time slot. Each free half
 * hour, lit when pointed at, adds an appointment of 30 minutes there when clicked; holding the pointer down and moving
 * it over the next free half hours of the day makes it longer. Each absence is a gray band over its time, with its
 * text, the whole column for a whole day; its half hours stay free. The slots of a request, if given, are blocks among
 * the appointments: the chosen one filled, the others dashed.
 */
export function WeekGrid({
  monday,
  today,
  activeDay,
  appointments,
  loading,
  absences,
  workingHours,
  travels,
  selectedId,
  onSelect,
  onPickSlot,
  request,
}: WeekGridProps) {
  const { t } = useTranslation();
  const { days, columns, firstHour, lastHour, pause } = layOut<Appointment | AskedSlot>(
    monday,
    [...appointments, ...(request?.slots ?? NO_SLOTS)],
    workingHours,
  );
  const top = (minutes: number) => ((minutes - firstHour * 60) / 60) * HOUR_HEIGHT;
  const hours = Array.from({ length: lastHour - firstHour }, (_, index) => firstHour + index);
  const gridStyle = { '--day-count': days.length, '--hour-height': `${String(HOUR_HEIGHT)}px` } as CSSProperties;
  const [selection, setSelection] = useState<Selection | null>(null);
  const range = selection && {
    first: Math.min(selection.anchor, selection.current),
    last: Math.max(selection.anchor, selection.current),
  };

  // The pointer released anywhere, even off the grid, ends the choice.
  useEffect(() => {
    if (selection === null) {
      return undefined;
    }
    const { day, anchor, current } = selection;
    function release() {
      setSelection(null);
      onPickSlot?.(addMinutes(day, Math.min(anchor, current)), addMinutes(day, Math.max(anchor, current) + HALF_HOUR));
    }
    // A gesture the browser takes over, such as a touch that scrolls the page, chooses nothing.
    function cancel() {
      setSelection(null);
    }
    window.addEventListener('pointerup', release);
    window.addEventListener('pointercancel', cancel);
    return () => {
      window.removeEventListener('pointerup', release);
      window.removeEventListener('pointercancel', cancel);
    };
  }, [selection, onPickSlot]);

  /** Moves the choice to the half hour pointed at, if every half hour from the first one pressed is free. */
  function extend(day: Date, start: number) {
    if (selection === null || !sameDay(selection.day, day)) {
      return;
    }
    const from = Math.min(selection.anchor, start);
    const to = Math.max(selection.anchor, start);
    const free = selection.free;
    const halfHours = Array.from({ length: (to - from) / HALF_HOUR + 1 }, (_, index) => from + index * HALF_HOUR);
    if (halfHours.every((halfHour) => free.includes(halfHour))) {
      setSelection({ ...selection, current: start });
    }
  }

  return (
    <div style={gridStyle} className={request && styles.requestGrid}>
      <div className={styles.days}>
        <div />
        {days.map((day, dayIndex) => {
          const isToday = sameDay(day, today);
          const isActive = activeDay !== undefined && sameDay(day, activeDay);
          // Today stays filled when it is also the day chosen.
          const numberClass = isToday ? styles.todayNumber : isActive ? styles.activeNumber : styles.dayNumber;
          const busy =
            onPickSlot !== undefined && columns.some((column) => sameDay(column.day, day) && column.placed.length > 0);
          return (
            <div
              key={day.getTime()}
              className={isToday || isActive ? styles.today : styles.day}
              aria-current={isToday ? 'date' : undefined}
              data-phone-day={dayIndex === request?.phoneDay || undefined}
            >
              {shortWeekday(day)} <span className={numberClass}>{day.getDate()}</span>
              {busy && (
                <Link
                  to={routePath(toIsoDate(day))}
                  className={styles.routeLink}
                  aria-label={t('route.open', { date: longDateText(day) })}
                  title={t('route.openTitle')}
                >
                  <MapIcon />
                </Link>
              )}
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
        {columns.map(({ day, placed }, dayIndex) => (
          <div
            key={day.getTime()}
            className={styles.column}
            data-phone-day={dayIndex === request?.phoneDay || undefined}
          >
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
            {absencesOf(day, absences).map((absence) => {
              const start =
                absence.start === undefined ? firstHour * 60 : Math.max(toMinutes(absence.start), firstHour * 60);
              const end = absence.end === undefined ? lastHour * 60 : Math.min(toMinutes(absence.end), lastHour * 60);
              return (
                end > start && (
                  <div
                    key={absence.id}
                    className={styles.absence}
                    data-testid="absence"
                    style={{ top: top(start), height: ((end - start) / 60) * HOUR_HEIGHT }}
                  >
                    {absence.text}
                  </div>
                )
              );
            })}
            {(onPickSlot === undefined ? [] : freeHalfHours(placed, firstHour, lastHour)).map((start, _, free) => (
              <button
                key={start}
                type="button"
                className={styles.freeSlot}
                // A tab stop for every half hour of the week would be too many: the keyboard adds an appointment
                // with "+ Nouveau rendez-vous" instead.
                tabIndex={-1}
                aria-label={t('appointments.newAt', {
                  day: longDateText(day),
                  time: hoursText(t, Math.floor(start / 60), start % 60),
                })}
                style={{ top: top(start), height: HOUR_HEIGHT / 2 }}
                onPointerDown={(event) => {
                  if (event.button !== 0) {
                    return;
                  }
                  // A touch keeps sending its moves to the element first touched: let them reach the next half hours.
                  if (event.currentTarget.hasPointerCapture(event.pointerId)) {
                    event.currentTarget.releasePointerCapture(event.pointerId);
                  }
                  setSelection({ day, free, anchor: start, current: start });
                }}
                onPointerEnter={() => {
                  extend(day, start);
                }}
                onClick={(event) => {
                  // A click without a pointer, from assistive technologies: the pointer has already chosen otherwise.
                  if (event.detail === 0) {
                    onPickSlot?.(addMinutes(day, start), addMinutes(day, start + HALF_HOUR));
                  }
                }}
              />
            ))}
            {selection !== null && range !== null && sameDay(selection.day, day) && (
              <div
                className={styles.selection}
                data-testid="selection"
                style={{ top: top(range.first), height: ((range.last - range.first + HALF_HOUR) / 60) * HOUR_HEIGHT }}
              />
            )}
            {loading &&
              LOADING_BLOCKS[dayIndex]?.map((hour) => (
                <span
                  key={hour}
                  className={`${skeleton.bone} ${styles.loadingBlock}`}
                  data-testid="appointment-loading"
                  aria-hidden="true"
                  style={{ top: hour * HOUR_HEIGHT + 2, height: HOUR_HEIGHT - 4 }}
                />
              ))}
            {placed.map(({ appointment: item, start, end, lane, lanes }) => {
              const startsAt = inFrance(item.startsAt);
              const width = 100 / lanes;
              const block = {
                time: t('appointments.timeRange', {
                  start: timeText(t, startsAt),
                  end: timeText(t, addMinutes(startsAt, item.durationMinutes)),
                }),
                travel: travels.get(item.id),
                tall: end - start >= 60,
                style: {
                  top: top(start),
                  height: Math.max(((end - start) / 60) * HOUR_HEIGHT, 0),
                  left: `calc(${String(width * lane)}% + 3px)`,
                  width: `calc(${String(width)}% - 6px)`,
                },
              };
              return isAsked(item) ? (
                <AppointmentBlock
                  key={item.id}
                  {...block}
                  name={item.name}
                  town={item.text}
                  selected={item.chosen}
                  look="asked"
                  onClick={() => {
                    request?.onChoose(item.id);
                  }}
                />
              ) : (
                <AppointmentBlock
                  key={item.id}
                  {...block}
                  name={sortName(item.customer)}
                  town={townOf(item.customer.address)}
                  selected={item.id === selectedId}
                  look={request?.near.has(item.id) === true ? 'near' : undefined}
                  onClick={
                    onSelect &&
                    (() => {
                      onSelect(item);
                    })
                  }
                />
              );
            })}
          </div>
        ))}
      </div>
    </div>
  );
}
