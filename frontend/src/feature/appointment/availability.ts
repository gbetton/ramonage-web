import type { WorkingHours } from '../workinghours/useWorkingHours';
import { periodsOf, type MinutesPeriod } from '../workinghours/workingHours';
import type { Placeable } from './agendaLayout';
import { addMinutes, minutesOfDay, sameDay } from './week';

/** A morning or an afternoon: free, with appointments but still some free time, or without any free time. */
export type PeriodAvailability = 'free' | 'busy' | 'full';

export interface DayAvailability {
  morning: PeriodAvailability;
  afternoon: PeriodAvailability;
  /** No free time left in the day. */
  full: boolean;
}

const SLOT_MINUTES = 30;
const DAY_MINUTES = 24 * 60;

/**
 * How free the morning and the afternoon of a day are, in slots of 30 minutes, from the appointments that start that
 * day; the one being changed, if given, does not count.
 */
export function dayAvailability(
  day: Date,
  hours: WorkingHours,
  appointments: readonly Placeable[],
  exceptId?: string,
): DayAvailability {
  const taken = appointments
    .filter((appointment) => appointment.id !== exceptId)
    .map((appointment) => ({ startsAt: new Date(appointment.startsAt), durationMinutes: appointment.durationMinutes }))
    .filter(({ startsAt }) => sameDay(startsAt, day))
    .map(({ startsAt, durationMinutes }) => {
      const endsAt = addMinutes(startsAt, durationMinutes);
      return { start: minutesOfDay(startsAt), end: sameDay(endsAt, startsAt) ? minutesOfDay(endsAt) : DAY_MINUTES };
    });
  const [morningPeriod, afternoonPeriod] = periodsOf(hours);
  const morning = availabilityOf(morningPeriod, taken);
  const afternoon = availabilityOf(afternoonPeriod, taken);
  return { morning, afternoon, full: morning === 'full' && afternoon === 'full' };
}

function availabilityOf(period: MinutesPeriod, taken: readonly MinutesPeriod[]): PeriodAvailability {
  let slots = 0;
  let takenSlots = 0;
  for (let start = period.start; start < period.end; start += SLOT_MINUTES) {
    const end = Math.min(start + SLOT_MINUTES, period.end);
    slots += 1;
    if (taken.some((appointment) => appointment.start < end && appointment.end > start)) {
      takenSlots += 1;
    }
  }
  if (takenSlots === 0) {
    return 'free';
  }
  return takenSlots === slots ? 'full' : 'busy';
}
