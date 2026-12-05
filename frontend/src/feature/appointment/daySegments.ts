import type { WorkingHours } from '../workinghours/useWorkingHours';
import { fromMinutes, periodsOf } from '../workinghours/workingHours';
import type { Appointment } from './useAppointments';
import { addMinutes, minutesOfDay, sameDay } from './week';

/** A part of the day, in minutes of the day: a free slot of 30 minutes, an appointment, or a time outside the hours. */
export type DaySegment =
  | { kind: 'free'; start: number; end: number; time: string }
  | { kind: 'appointment'; start: number; end: number; appointment: Appointment }
  | { kind: 'break' | 'outside'; start: number; end: number };

const SLOT_MINUTES = 30;
const DAY_MINUTES = 24 * 60;

/**
 * The day, from the start of the morning to the end of the afternoon, widened to show every appointment: each free
 * slot of the working hours, each appointment as one segment, and the times outside the working hours, the break
 * between the morning and the afternoon or before and after them. The appointment being changed, if given, is left out.
 */
export function daySegments(
  day: Date,
  hours: WorkingHours,
  appointments: readonly Appointment[],
  exceptId?: string,
): DaySegment[] {
  const [morning, afternoon] = periodsOf(hours);
  const taken = appointments
    .filter((appointment) => appointment.id !== exceptId && sameDay(new Date(appointment.startsAt), day))
    .map((appointment) => {
      const startsAt = new Date(appointment.startsAt);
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
  const working = (minutes: number) =>
    (minutes >= morning.start && minutes < morning.end) || (minutes >= afternoon.start && minutes < afternoon.end);

  const segments: DaySegment[] = [];
  let minutes = first;
  while (minutes < last) {
    const now = minutes;
    const appointment = taken.find(({ start, end }) => start <= now && end > now);
    if (appointment !== undefined) {
      segments.push({ kind: 'appointment', start: now, end: appointment.end, appointment: appointment.appointment });
      minutes = appointment.end;
    } else if (working(now)) {
      segments.push({ kind: 'free', start: now, end: now + SLOT_MINUTES, time: fromMinutes(now) });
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
