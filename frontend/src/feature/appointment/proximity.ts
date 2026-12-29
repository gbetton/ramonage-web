import type { FreeDay, FreePeriod, FreeSlot } from './useFreeDays';

/**
 * A morning or an afternoon once a customer is chosen: with a free slot near another appointment, with free slots
 * but none near, or without any free slot.
 */
export type PeriodProximity = 'near' | 'far' | 'full';

/** Whether the appointments of a customer are near the customer chosen. */
export type IsNear = (customerId: string) => boolean;

/**
 * Whether a free slot is near another appointment: the previous or the next one of its half-day is near. In a morning
 * or an afternoon without any appointment, every free slot is near, the whole half-day being free for the visit.
 */
export function isNearSlot(period: FreePeriod, slot: FreeSlot, isNear: IsNear): boolean {
  return period.availability === 'free' || slot.besideCustomerIds.some(isNear);
}

/** Whether a free slot of the half-day is near another appointment. */
export function periodProximity(period: FreePeriod, isNear: IsNear): PeriodProximity {
  if (period.slots.length === 0) {
    return 'full';
  }
  return period.slots.some((slot) => isNearSlot(period, slot, isNear)) ? 'near' : 'far';
}

/**
 * The customers whose road can change which free slots of the days are near: those of the appointments beside one,
 * once each, in the order of the slots. The roads to the others need not be asked.
 */
export function customersBesideFreeSlots(days: readonly FreeDay[]): string[] {
  return customersBeside(days.flatMap(({ morning, afternoon }) => [...morning.slots, ...afternoon.slots]));
}

function customersBeside(slots: readonly FreeSlot[]): string[] {
  return [...new Set(slots.flatMap((slot) => slot.besideCustomerIds))];
}

/** A free slot of 30 minutes to suggest: its day, "2026-12-15", and its start, "08:30". */
export interface SuggestedSlot {
  date: string;
  time: string;
}

/** The earliest slot of the days that can be suggested, or undefined when they have none. */
export function nextFreeSlot(days: readonly FreeDay[]): SuggestedSlot | undefined {
  for (const { date, morning, afternoon } of days) {
    const slot = [...morning.slots, ...afternoon.slots].find(({ suggested }) => suggested);
    if (slot !== undefined) {
      return { date, time: slot.time };
    }
  }
  return undefined;
}

/** Whether the appointments of a customer are near: undefined while its road is not known yet. */
export type Nearness = (customerId: string) => boolean | undefined;

/** The earliest near slot: found, none in the days, or not known while an earlier slot may still be near. */
export type NearSearch = { kind: 'slot'; slot: SuggestedSlot } | { kind: 'none' } | { kind: 'unknown' };

/**
 * The earliest slot of the days to suggest near another appointment, by the same rule as the calendar and the slots of
 * the day. It is known as soon as every slot before it is far, though later roads are not known yet.
 */
export function nextNearSlot(days: readonly FreeDay[], nearness: Nearness): NearSearch {
  for (const { date, morning, afternoon } of days) {
    for (const period of [morning, afternoon]) {
      for (const slot of period.slots.filter(({ suggested }) => suggested)) {
        if (isNearSlot(period, slot, (customerId) => nearness(customerId) === true)) {
          return { kind: 'slot', slot: { date, time: slot.time } };
        }
        if (isNearSlot(period, slot, (customerId) => nearness(customerId) !== false)) {
          return { kind: 'unknown' };
        }
      }
    }
  }
  return { kind: 'none' };
}

/** The customers whose road can make a slot to suggest near, in the order of the slots. */
export function customersBesideSuggestedSlots(days: readonly FreeDay[]): string[] {
  return customersBeside(
    days.flatMap(({ morning, afternoon }) =>
      [...morning.slots, ...afternoon.slots].filter(({ suggested }) => suggested),
    ),
  );
}
