import { inFrance } from '../../common/franceTime';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { periodsOf, type MinutesPeriod } from '../workinghours/workingHours';
import { addDays, addMinutes, minutesOfDay, sameDay } from '../../common/week';

/** What the layout needs of an appointment. */
export interface Placeable {
  id: string;
  startsAt: string;
  durationMinutes: number;
}

/** An appointment in its day column: from and to, in minutes of the day, and its lane among those it overlaps. */
export interface Placed<T extends Placeable> {
  appointment: T;
  start: number;
  end: number;
  lane: number;
  lanes: number;
}

/** The hours shown until the working hours are known: those of a new instance. */
const FIRST_HOUR = 8;
const LAST_HOUR = 18;

const DAY_MINUTES = 24 * 60;

/** The shortest appointment, and the step of its start and end, in minutes. */
export const HALF_HOUR = 30;

/**
 * Places the appointments of the week in their day columns, Monday to Saturday, and Sunday too when one starts that
 * day. The hours shown are the whole hours of the working day, from the start of the morning to the end of the
 * afternoon, widened to show every appointment; the break between them is given in minutes of the day, when there is
 * one. An appointment that goes past midnight is cut at the end of its day. Appointments that overlap share their
 * column side by side.
 */
export function layOut<T extends Placeable>(monday: Date, appointments: readonly T[], hours?: WorkingHours) {
  const sunday = addDays(monday, 6);
  const dayCount = appointments.some((appointment) => sameDay(inFrance(appointment.startsAt), sunday)) ? 7 : 6;
  const days = Array.from({ length: dayCount }, (_, index) => addDays(monday, index));
  const periods = hours === undefined ? undefined : periodsOf(hours);
  let firstHour = periods === undefined ? FIRST_HOUR : Math.floor(periods[0].start / 60);
  let lastHour = periods === undefined ? LAST_HOUR : Math.ceil(periods[1].end / 60);
  const pause: MinutesPeriod | null =
    periods !== undefined && periods[0].end < periods[1].start
      ? { start: periods[0].end, end: periods[1].start }
      : null;
  const columns = days.map((day) => {
    const items = appointments
      .map((appointment) => {
        const startsAt = inFrance(appointment.startsAt);
        const start = minutesOfDay(startsAt);
        const endsAt = addMinutes(startsAt, appointment.durationMinutes);
        const end = sameDay(endsAt, startsAt) ? minutesOfDay(endsAt) : DAY_MINUTES;
        return { appointment, startsAt, start, end };
      })
      .filter((item) => sameDay(item.startsAt, day))
      .sort((a, b) => a.start - b.start || b.end - a.end);
    for (const item of items) {
      firstHour = Math.min(firstHour, Math.floor(item.start / 60));
      lastHour = Math.max(lastHour, Math.ceil(item.end / 60));
    }
    return { day, placed: inLanes(items) };
  });
  return { days, columns, firstHour, lastHour, pause };
}

/**
 * The half hours of a column, from [firstHour] to [lastHour], in minutes of the day, that none of its appointments
 * takes: those where a new appointment can start.
 */
export function freeHalfHours(placed: readonly { start: number; end: number }[], firstHour: number, lastHour: number) {
  return Array.from({ length: (lastHour - firstHour) * 2 }, (_, index) => firstHour * 60 + index * HALF_HOUR).filter(
    (start) => !placed.some((item) => item.start < start + HALF_HOUR && item.end > start),
  );
}

/** Gives each appointment the first free lane of its group of overlapping appointments. */
function inLanes<T extends Placeable>(items: { appointment: T; start: number; end: number }[]): Placed<T>[] {
  const placed: Placed<T>[] = [];
  let group: Placed<T>[] = [];
  let groupEnd = -1;
  for (const item of items) {
    if (item.start >= groupEnd) {
      group = [];
    }
    const laneEnds = group.reduce<number[]>((ends, other) => {
      ends[other.lane] = Math.max(ends[other.lane] ?? 0, other.end);
      return ends;
    }, []);
    const free = laneEnds.findIndex((end) => end <= item.start);
    const lane = free === -1 ? laneEnds.length : free;
    const current: Placed<T> = { ...item, lane, lanes: 1 };
    group.push(current);
    placed.push(current);
    groupEnd = Math.max(groupEnd, item.end);
    const lanes = Math.max(...group.map((other) => other.lane)) + 1;
    for (const other of group) {
      other.lanes = lanes;
    }
  }
  return placed;
}
