import { inFrance } from '../../common/franceTime';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { periodsOf, toMinutes } from '../workinghours/workingHours';
import type { Appointment } from './useAppointments';
import type { FreeDay, FreePeriod, FreeSlot } from './useFreeDays';
import { addMinutes, minutesOfDay, sameDay } from '../../common/week';

/** A part of the day, in minutes of the day: a free slot of 30 minutes, an appointment, or a time outside the hours. */
export type DaySegment =
  | { kind: 'free'; start: number; end: number; slot: FreeSlot; period: FreePeriod }
  | { kind: 'appointment'; start: number; end: number; appointment: Appointment }
  | { kind: 'break' | 'outside'; start: number; end: number };

const SLOT_MINUTES = 30;
const DAY_MINUTES = 24 * 60;

/**
 * The day, from the start of the morning to the end of the afternoon, widened to show every appointment: each free
 * slot, each appointment as one segment, and the times outside the working hours, the break between the morning and the
 * afternoon or before and after them. The appointment being changed, if given, is left out.
 */
export function daySegments(
  day: Date,
  hours: WorkingHours,
  freeDay: FreeDay,
  appointments: readonly Appointment[],
  exceptId?: string,
): DaySegment[] {
  const [morning, afternoon] = periodsOf(hours);
  const free = new Map(
    [freeDay.morning, freeDay.afternoon].flatMap((period) =>
      period.slots.map((slot) => [toMinutes(slot.time), { slot, period }] as const),
    ),
  );
  const taken = appointments
    .filter((appointment) => appointment.id !== exceptId)
    .map((appointment) => ({ appointment, startsAt: inFrance(appointment.startsAt) }))
    .filter(({ startsAt }) => sameDay(startsAt, day))
    .map(({ appointment, startsAt }) => {
      const endsAt = addMinutes(startsAt, appointment.durationMinutes);
      return {
        appointment,
        start: minutesOfDay(startsAt),
        end: sameDay(endsAt, startsAt) ? minutesOfDay(endsAt) : DAY_MINUTES,
      };
    })
    .sort((a, b) => a.start - b.start);
  const first = Math.min(morning.start, ...taken.map(({ start }) => start));
  const last = Math.max(afternoon.end, ...taken.map(({ end }) => end));

  const segments: DaySegment[] = [];
  let minutes = first;
  while (minutes < last) {
    const now = minutes;
    const appointment = taken.find(({ start, end }) => start <= now && end > now);
    const freeSlot = free.get(now);
    if (appointment !== undefined) {
      segments.push({ kind: 'appointment', start: now, end: appointment.end, appointment: appointment.appointment });
      minutes = appointment.end;
    } else if (freeSlot !== undefined) {
      segments.push({ kind: 'free', start: now, end: now + SLOT_MINUTES, ...freeSlot });
      minutes = now + SLOT_MINUTES;
    } else {
      const kind = now >= morning.end && now < afternoon.start ? 'break' : 'outside';
      const previous = segments.at(-1);
      if (previous?.kind === kind) {
        previous.end = now + SLOT_MINUTES;
      } else {
        segments.push({ kind, start: now, end: now + SLOT_MINUTES });
      }
      minutes = now + SLOT_MINUTES;
    }
  }
  return segments;
}
