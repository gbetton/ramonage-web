import type { WorkingHours } from '../workinghours/useWorkingHours';
import { periodsOf } from '../workinghours/workingHours';
import type { DaySegment } from './daySegments';

/**
 * A morning or an afternoon once a customer is chosen: with a free slot near another appointment, with free slots
 * but none near, or without any free slot.
 */
export type PeriodProximity = 'near' | 'far' | 'full';

/** Whether the appointments of a customer are near the customer chosen. */
export type IsNear = (customerId: string) => boolean;

type AppointmentSegment = Extract<DaySegment, { kind: 'appointment' }>;

const isAppointment = (segment: DaySegment): segment is AppointmentSegment => segment.kind === 'appointment';

/**
 * The starts of the free slots near another appointment: those whose previous or next appointment in the same
 * morning or afternoon is near. In a morning or an afternoon without any appointment, every free slot is near, the
 * whole half-day being free for the visit; in another, a free slot without any appointment before or after it is not.
 */
export function nearSlots(segments: readonly DaySegment[], hours: WorkingHours, isNear: IsNear): Set<number> {
  const near = new Set<number>();
  for (const period of periodsOf(hours)) {
    const inPeriod = segments.filter((segment) => segment.start < period.end && segment.end > period.start);
    const isEmpty = !inPeriod.some(isAppointment);
    inPeriod.forEach((segment, index) => {
      if (segment.kind !== 'free') {
        return;
      }
      if (isEmpty) {
        near.add(segment.start);
        return;
      }
      const neighbors = [
        inPeriod.slice(0, index).findLast(isAppointment),
        inPeriod.slice(index + 1).find(isAppointment),
      ];
      if (neighbors.some((neighbor) => neighbor !== undefined && isNear(neighbor.appointment.customer.id))) {
        near.add(segment.start);
      }
    });
  }
  return near;
}

/**
 * The customers whose road can change which free slots are near, or is shown next to their appointment: those of the
 * appointments just before or after a free slot of their morning or afternoon, the only ones a free slot looks at.
 * The roads to the others, between two appointments or in full half-days, need not be asked.
 */
export function customersBesideFreeSlots(segments: readonly DaySegment[], hours: WorkingHours): string[] {
  return periodsOf(hours).flatMap((period) => {
    const inPeriod = segments.filter((segment) => segment.start < period.end && segment.end > period.start);
    return inPeriod.flatMap((segment, index) =>
      isAppointment(segment) && (inPeriod[index - 1]?.kind === 'free' || inPeriod[index + 1]?.kind === 'free')
        ? [segment.appointment.customer.id]
        : [],
    );
  });
}

/** For the morning and the afternoon: whether one of their free slots is near another appointment. */
export function periodsProximity(
  segments: readonly DaySegment[],
  hours: WorkingHours,
  isNear: IsNear,
): { morning: PeriodProximity; afternoon: PeriodProximity } {
  const near = nearSlots(segments, hours, isNear);
  const [morning, afternoon] = periodsOf(hours).map((period): PeriodProximity => {
    const free = segments.filter(
      (segment) => segment.kind === 'free' && segment.start >= period.start && segment.start < period.end,
    );
    if (free.length === 0) {
      return 'full';
    }
    return free.some((segment) => near.has(segment.start)) ? 'near' : 'far';
  }) as [PeriodProximity, PeriodProximity];
  return { morning, afternoon };
}
