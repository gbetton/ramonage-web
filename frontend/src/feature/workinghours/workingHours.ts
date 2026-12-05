import type { WorkingHours } from './useWorkingHours';

/** A period of work, in minutes of the day. */
export interface MinutesPeriod {
  start: number;
  end: number;
}

const SLOT_MINUTES = 30;

/** "08:30" → 510. */
export function toMinutes(time: string): number {
  const [hours = '', minutes = ''] = time.split(':');
  return Number(hours) * 60 + Number(minutes);
}

/** 510 → "08:30". */
export function fromMinutes(minutes: number): string {
  return `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
}

/** Every half hour from [from] to [to], both included: "08:00", "08:30"… */
export function halfHours(from: string, to: string): string[] {
  const times: string[] = [];
  for (let minutes = toMinutes(from); minutes <= toMinutes(to); minutes += SLOT_MINUTES) {
    times.push(fromMinutes(minutes));
  }
  return times;
}

/** The times the working hours can take: every half hour from 06:00 to 22:00, as the back end accepts them. */
export const WORK_TIMES: readonly string[] = halfHours('06:00', '22:00');

/** The morning, then the afternoon, in minutes of the day. */
export function periodsOf(hours: WorkingHours): [MinutesPeriod, MinutesPeriod] {
  return [hours.morning, hours.afternoon].map((period) => ({
    start: toMinutes(period.start),
    end: toMinutes(period.end),
  })) as [MinutesPeriod, MinutesPeriod];
}

/** Why the working hours are not valid: the key of its message in `workingHours.error`, or null if they are. */
export type WorkingHoursError = 'period' | 'overlap';

export function workingHoursError(hours: WorkingHours): WorkingHoursError | null {
  const [morning, afternoon] = periodsOf(hours);
  if (morning.start >= morning.end || afternoon.start >= afternoon.end) {
    return 'period';
  }
  return morning.end > afternoon.start ? 'overlap' : null;
}
