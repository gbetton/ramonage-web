import { addDays, addMinutes, minutesOfDay, sameDay } from './week';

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

/** The hours shown by default: the working day. */
export const FIRST_HOUR = 8;
export const LAST_HOUR = 19;

const DAY_MINUTES = 24 * 60;

/**
 * Places the appointments of the week in their day columns, Monday to Saturday, and Sunday too when one starts that
 * day. The hours shown are 8 h to 19 h, widened to show every appointment. An appointment that goes past midnight is
 * cut at the end of its day. Appointments that overlap share their column side by side.
 */
export function layOut<T extends Placeable>(monday: Date, appointments: readonly T[]) {
  const sunday = addDays(monday, 6);
  const dayCount = appointments.some((appointment) => sameDay(new Date(appointment.startsAt), sunday)) ? 7 : 6;
  const days = Array.from({ length: dayCount }, (_, index) => addDays(monday, index));
  let firstHour = FIRST_HOUR;
  let lastHour = LAST_HOUR;
  const columns = days.map((day) => {
    const items = appointments
      .map((appointment) => {
        const startsAt = new Date(appointment.startsAt);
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
  return { days, columns, firstHour, lastHour };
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
