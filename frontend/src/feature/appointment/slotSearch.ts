import { absenceAt, absencesOf } from '../absence/absenceSlots';
import type { Absence } from '../absence/useAbsences';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { fromMinutes } from '../workinghours/workingHours';
import { daySegments, type DaySegment } from './daySegments';
import { customersBesideFreeSlots, nearSlots, type IsNear } from './proximity';
import type { Appointment } from './useAppointments';
import { addDays, addMinutes, minutesOfDay, sameDay, toIsoDate } from './week';

/** How many months ahead the next free slots are looked for. */
export const SEARCH_MONTHS = 3;

const SUNDAY = 0;
const SLOT_MINUTES = 30;

/** A free slot of 30 minutes to suggest: its day, "2026-12-15", and its start, "08:30". */
export interface SuggestedSlot {
  date: string;
  time: string;
}

/** What the next free slots are looked for among, and what they must leave alone. */
export interface SlotSearch {
  /** The moment the search starts from: the free slots starting before it are gone by. */
  now: Date;
  hours: WorkingHours;
  /** The appointments of the days searched. */
  appointments: readonly Appointment[];
  /** The absences of the days searched: their free slots are skipped. */
  absences: readonly Absence[];
  /** The appointment being changed, if any: its own slot is not suggested, though it is left free around it. */
  changed: Pick<Appointment, 'id' | 'startsAt' | 'durationMinutes'> | undefined;
}

/** The first day after the search: today and the next 3 months are searched. */
export function searchEnd(now: Date, months = SEARCH_MONTHS): Date {
  return new Date(now.getFullYear(), now.getMonth() + months, now.getDate());
}

/** The days searched, from today up to [end], excluded: Sundays cannot be chosen, so they are left out. */
export function searchDays(now: Date, end: Date): Date[] {
  const days: Date[] = [];
  for (let day = new Date(now.getFullYear(), now.getMonth(), now.getDate()); day < end; day = addDays(day, 1)) {
    if (day.getDay() !== SUNDAY) {
      days.push(day);
    }
  }
  return days;
}

/** The segments of a day, without the appointment being changed, which may move. */
function segmentsOf(day: Date, search: SlotSearch): DaySegment[] {
  return daySegments(day, search.hours, search.appointments, search.changed?.id);
}

/**
 * The starts of the free slots of the day that can be suggested: not gone by, not during an absence, and not the
 * slot of the appointment being changed.
 */
function openStarts(day: Date, segments: readonly DaySegment[], search: SlotSearch): number[] {
  const dayAbsences = absencesOf(day, search.absences);
  const changedStart = search.changed === undefined ? undefined : new Date(search.changed.startsAt);
  const changed =
    search.changed === undefined || changedStart === undefined || !sameDay(changedStart, day)
      ? undefined
      : {
          start: minutesOfDay(changedStart),
          end: minutesOfDay(addMinutes(changedStart, search.changed.durationMinutes)),
        };
  const isToday = sameDay(day, search.now);
  const nowMinutes = minutesOfDay(search.now);
  return segments
    .filter((segment) => segment.kind === 'free')
    .map((segment) => segment.start)
    .filter(
      (start) =>
        (!isToday || start >= nowMinutes) &&
        absenceAt(dayAbsences, start) === undefined &&
        (changed === undefined || start + SLOT_MINUTES <= changed.start || start >= changed.end),
    );
}

function slotAt(day: Date, minutes: number): SuggestedSlot {
  return { date: toIsoDate(day), time: fromMinutes(minutes) };
}

/** The earliest free slot of the days, or undefined when they have none. */
export function nextFreeSlot(days: readonly Date[], search: SlotSearch): SuggestedSlot | undefined {
  for (const day of days) {
    const [start] = openStarts(day, segmentsOf(day, search), search);
    if (start !== undefined) {
      return slotAt(day, start);
    }
  }
  return undefined;
}

/** Whether the appointments of a customer are near: undefined while its road is not known yet. */
export type Nearness = (customerId: string) => boolean | undefined;

/** The earliest near slot: found, none in the days, or not known while an earlier slot may still be near. */
export type NearSearch = { kind: 'slot'; slot: SuggestedSlot } | { kind: 'none' } | { kind: 'unknown' };

/**
 * The earliest free slot of the days near another appointment, by the same rule as the calendar and the slots of the
 * day. It is known as soon as every free slot before it is far, though later roads are not known yet.
 */
export function nextNearSlot(days: readonly Date[], search: SlotSearch, nearness: Nearness): NearSearch {
  const surely: IsNear = (customerId) => nearness(customerId) === true;
  const maybe: IsNear = (customerId) => nearness(customerId) !== false;
  for (const day of days) {
    const segments = segmentsOf(day, search);
    const near = nearSlots(segments, search.hours, surely);
    const mayBeNear = nearSlots(segments, search.hours, maybe);
    for (const start of openStarts(day, segments, search)) {
      if (near.has(start)) {
        return { kind: 'slot', slot: slotAt(day, start) };
      }
      if (mayBeNear.has(start)) {
        return { kind: 'unknown' };
      }
    }
  }
  return { kind: 'none' };
}

/**
 * The customers whose road can make a free slot of the days near: those of the appointments beside one, in the order of
 * the days and of their appointments.
 */
export function customersBesideSlots(days: readonly Date[], search: SlotSearch): string[] {
  return [...new Set(days.flatMap((day) => customersBesideFreeSlots(segmentsOf(day, search), search.hours)))];
}
