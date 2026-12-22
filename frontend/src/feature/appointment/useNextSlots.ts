import { useState } from 'react';
import { useUpcomingAbsences } from '../absence/useAbsences';
import { useDistancesInOrder } from '../location/useDistances';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import {
  customersBesideSlots,
  nextFreeSlot,
  nextNearSlot,
  searchDays,
  searchEnd,
  type Nearness,
  type SlotSearch,
  type SuggestedSlot,
} from './slotSearch';
import { useAppointmentsOfMonths, type Appointment } from './useAppointments';
import { isWithin } from './useNearness';

/**
 * A suggestion: a free slot found, none in the months searched, still looked for, or, near another appointment,
 * no customer chosen yet.
 */
export type Suggestion =
  { kind: 'slot'; slot: SuggestedSlot } | { kind: 'none' } | { kind: 'searching' } | { kind: 'noCustomer' };

export interface NextSlots {
  earliest: Suggestion;
  near: Suggestion;
  /** The last day searched. */
  lastDay: Date;
}

interface NextSlotsOptions {
  workingHours: WorkingHours | undefined;
  customerId: string | undefined;
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
  /** The appointment being changed, if any. */
  changed: Appointment | undefined;
}

/**
 * How many roads are asked at a time: about 2 seconds for the routing service when none is known yet, so that a near
 * slot early in the coming days shows at once.
 */
const ROADS_AT_A_TIME = 10;

/**
 * The earliest free slot of 30 minutes from now on, and the earliest near another appointment of the customer chosen,
 * within the next 3 months, without the slots during an absence. The roads are asked in the order of the slots, a few
 * at a time, those far as the crow flies answered at once, and the near slot shows as soon as every free slot
 * before it is known to be far: the next roads are then not asked.
 */
export function useNextSlots({ workingHours, customerId, nearness, changed }: NextSlotsOptions): NextSlots {
  // The search starts when the form opens: it does not move while the form stays open.
  const [now] = useState(() => new Date());
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const end = searchEnd(now);
  const days = searchDays(now, end);
  const lastDay = new Date(end.getFullYear(), end.getMonth(), end.getDate() - 1);
  const appointments = useAppointmentsOfMonths(today, end);
  const absences = useUpcomingAbsences();
  const travel = usePlanningSettings().data?.travel;
  // How many batches of roads are asked, for the customer chosen: back to one for another customer.
  const [asked, setAsked] = useState({ customerId, batches: 1 });
  const batches = asked.customerId === customerId ? asked.batches : 1;

  const search: SlotSearch | undefined =
    workingHours === undefined || appointments.data === undefined || !absences.isSuccess
      ? undefined
      : { now, hours: workingHours, appointments: appointments.data, absences: absences.data, changed };
  const others = search === undefined ? [] : customersBesideSlots(days, search).filter((other) => other !== customerId);
  // Asked once the settings say whether the maximum is in kilometers or minutes: the others beyond it as the
  // crow flies are answered at once as far.
  const roads = useDistancesInOrder(travel === undefined ? undefined : customerId, others, ROADS_AT_A_TIME, batches, {
    travel: travel ?? 'distance',
    maximum: nearness,
  });

  if (search === undefined) {
    return { earliest: { kind: 'searching' }, near: { kind: 'searching' }, lastDay };
  }
  const freeSlot = nextFreeSlot(days, search);
  const earliest: Suggestion = freeSlot === undefined ? { kind: 'none' } : { kind: 'slot', slot: freeSlot };
  if (customerId === undefined) {
    return { earliest, near: { kind: 'noCustomer' }, lastDay };
  }
  if (travel === undefined) {
    return { earliest, near: { kind: 'searching' }, lastDay };
  }
  // A road missing, as to an address not located, is not near, as in the calendar.
  const isNear: Nearness = (other) => {
    if (other === customerId) {
      return true;
    }
    const road = roads.roads.get(other);
    if (road !== undefined) {
      return isWithin(road, travel, nearness);
    }
    return roads.settled.has(other) ? false : undefined;
  };
  const near = nextNearSlot(days, search, isNear);
  if (near.kind !== 'unknown') {
    return { earliest, near, lastDay };
  }
  // An earlier slot may still be near: once the roads asked are settled, the next ones are asked, and React renders
  // again at once.
  const askedCount = Math.min(others.length, batches * ROADS_AT_A_TIME);
  if (roads.settled.size === askedCount && askedCount < others.length) {
    setAsked({ customerId, batches: batches + 1 });
  }
  return { earliest, near: { kind: 'searching' }, lastDay };
}
