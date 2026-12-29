import { fromFrance } from '../../common/franceTime';

// Dates of the agenda, with the native Date only: a day is a Date at local midnight, and a time follows the clock in
// France, as inFrance gives it (common/franceTime.ts).

function pad(value: number): string {
  return String(value).padStart(2, '0');
}

/** "2026-12-07": a day, as in the address of the agenda and in a date field. */
export function toIsoDate(date: Date): string {
  return `${String(date.getFullYear())}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** "09:30": a time, as in a time field. */
export function toIsoTime(date: Date): string {
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** The day of "2026-12-07", at midnight, or null if the text is not a valid day. */
export function parseIsoDate(text: string | null | undefined): Date | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text ?? '');
  if (match === null) {
    return null;
  }
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  const date = new Date(year, month - 1, day);
  return date.getMonth() === month - 1 && date.getDate() === day ? date : null;
}

/** The moment of a day ("2026-12-07") and a time ("09:30"), or null if either is not valid. */
export function atTime(day: string, time: string): Date | null {
  const date = parseIsoDate(day);
  const match = /^(\d{2}):(\d{2})$/.exec(time);
  if (date === null || match === null) {
    return null;
  }
  date.setHours(Number(match[1]), Number(match[2]));
  return date;
}

export function addDays(date: Date, days: number): Date {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
}

export function addMinutes(date: Date, minutes: number): Date {
  return new Date(date.getTime() + minutes * 60_000);
}

/** The first days of the months from the one of [from] to the one of the day before [to]. */
export function monthsBetween(from: Date, to: Date): Date[] {
  const months: Date[] = [];
  for (let month = new Date(from.getFullYear(), from.getMonth(), 1); month < to;) {
    months.push(month);
    month = new Date(month.getFullYear(), month.getMonth() + 1, 1);
  }
  return months;
}

/** The Monday of the week of the date, at midnight. */
export function mondayOf(date: Date): Date {
  // getDay(): 0 for Sunday, which ends the week.
  return addDays(date, -((date.getDay() + 6) % 7));
}

export function sameDay(a: Date, b: Date): boolean {
  return toIsoDate(a) === toIsoDate(b);
}

/** Minutes since the midnight of the date's day. */
export function minutesOfDay(date: Date): number {
  return date.getHours() * 60 + date.getMinutes();
}

/** "2026-12-07T09:30:00+01:00": a day and time of the clock in France for the API, with their offset. */
export function toOffsetDateTime(date: Date): string {
  const shown = Date.UTC(date.getFullYear(), date.getMonth(), date.getDate(), date.getHours(), date.getMinutes());
  const offset = Math.round((shown - fromFrance(date).getTime()) / 60_000);
  const sign = offset < 0 ? '-' : '+';
  const absolute = Math.abs(offset);
  return (
    `${toIsoDate(date)}T${toIsoTime(date)}:${pad(date.getSeconds())}` +
    `${sign}${pad(Math.floor(absolute / 60))}:${pad(absolute % 60)}`
  );
}
