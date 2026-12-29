import { useState } from 'react';
import { nowInFrance } from '../../common/franceTime';
import { useDistancesInOrder } from '../location/useDistances';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import {
  customersBesideSuggestedSlots,
  nextFreeSlot,
  nextNearSlot,
  type Nearness,
  type SuggestedSlot,
} from './proximity';
import { useFreeDays } from './useFreeDays';
import { isWithin } from './useNearness';

export interface NextSlots {
  /** The slots to propose, the earliest first: one or two, or none while they are looked for or without any. */
  slots: SuggestedSlot[];
  /** Whether a slot may still be found. */
  searching: boolean;
  /** The last day searched. */
  lastDay: Date;
}

interface NextSlotsOptions {
  customerId: string | undefined;
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
  /** The appointment being changed, if any: its own slot is not suggested. */
  exceptId: string | undefined;
}

/** How many months ahead the next free slots are looked for. */
const SEARCH_MONTHS = 3;

/**
 * How many roads are asked at a time: about 2 seconds for the routing service when none is known yet, so that a near
 * slot early in the coming days shows at once.
 */
const ROADS_AT_A_TIME = 10;

/**
 * The earliest free slot of 30 minutes from now on, and once a customer is chosen, the earliest near another appointment
 * when it is a later one, within the next 3 months, without the slots during an absence. The roads are asked in the order of the slots, a few
 * at a time, those far as the crow flies answered at once, and the near slot shows as soon as every free slot
 * before it is known to be far: the next roads are then not asked.
 */
export function useNextSlots({ customerId, nearness, exceptId }: NextSlotsOptions): NextSlots {
  // The search starts when the form opens: it does not move while the form stays open.
  const [now] = useState(nowInFrance);
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const end = new Date(now.getFullYear(), now.getMonth() + SEARCH_MONTHS, now.getDate());
  const lastDay = new Date(end.getFullYear(), end.getMonth(), end.getDate() - 1);
  const days = useFreeDays(today, end, exceptId);
  const travel = usePlanningSettings().data?.travel;
  // How many batches of roads are asked, for the customer chosen: back to one for another customer.
  const [asked, setAsked] = useState({ customerId, batches: 1 });
  const batches = asked.customerId === customerId ? asked.batches : 1;

  const others = customersBesideSuggestedSlots(days ?? []).filter((other) => other !== customerId);
  // Asked once the settings say whether the maximum is in kilometers or minutes: the others beyond it as the
  // crow flies are answered at once as far.
  const roads = useDistancesInOrder(travel === undefined ? undefined : customerId, others, ROADS_AT_A_TIME, batches, {
    travel: travel ?? 'distance',
    maximum: nearness,
  });

  if (days === undefined) {
    return { slots: [], searching: true, lastDay };
  }
  const earliest = nextFreeSlot(days);
  if (earliest === undefined) {
    return { slots: [], searching: false, lastDay };
  }
  if (customerId === undefined || travel === undefined) {
    return { slots: [earliest], searching: customerId !== undefined, lastDay };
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
  const near = nextNearSlot(days, isNear);
  if (near.kind !== 'unknown') {
    const isLater = near.kind === 'slot' && (near.slot.date !== earliest.date || near.slot.time !== earliest.time);
    return { slots: isLater ? [earliest, near.slot] : [earliest], searching: false, lastDay };
  }
  // An earlier slot may still be near: once the roads asked are settled, the next ones are asked, and React renders
  // again at once.
  const askedCount = Math.min(others.length, batches * ROADS_AT_A_TIME);
  if (roads.settled.size === askedCount && askedCount < others.length) {
    setAsked({ customerId, batches: batches + 1 });
  }
  return { slots: [earliest], searching: true, lastDay };
}
