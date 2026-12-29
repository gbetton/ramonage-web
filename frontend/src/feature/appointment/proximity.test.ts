import { describe, expect, it } from 'vitest';
import { busyWith, freeDay, fullPeriod, notSuggested, slotsBetween } from './freeDayFixtures';
import {
  customersBesideFreeSlots,
  customersBesideSuggestedSlots,
  isNearSlot,
  nextFreeSlot,
  nextNearSlot,
  periodProximity,
} from './proximity';

/** Only the appointments of the customer "near" are near. */
const isNear = (customerId: string) => customerId === 'near';

/** A near slot found. */
const slot = (date: string, time: string) => ({ kind: 'slot', slot: { date, time } });

const full = { morning: fullPeriod, afternoon: fullPeriod };

describe('isNearSlot', () => {
  it('finds the free slots whose previous or next appointment of the half-day is near', () => {
    const period = busyWith(
      slotsBetween('08:00', '09:00', { beside: ['near'] }),
      slotsBetween('10:00', '11:00', { beside: ['far', 'near'] }),
      slotsBetween('11:30', '12:00', { beside: ['far'] }),
    );

    expect(period.slots.filter((free) => isNearSlot(period, free, isNear)).map(({ time }) => time)).toEqual([
      '08:00',
      '08:30',
      '10:00',
      '10:30',
    ]);
  });
});

describe('periodProximity', () => {
  it('tells whether a free slot is near, none is, or none is free', () => {
    const day = freeDay('2026-12-10');

    expect(periodProximity(day.morning, isNear)).toBe('near');
    expect(periodProximity(busyWith(slotsBetween('08:00', '09:00', { beside: ['near'] })), isNear)).toBe('near');
    expect(periodProximity(busyWith(slotsBetween('08:00', '09:00', { beside: ['far'] })), isNear)).toBe('far');
    expect(periodProximity(fullPeriod, isNear)).toBe('full');
  });
});

describe('nextFreeSlot', () => {
  it('finds the earliest slot suggested, whatever the full days and the slots that are not', () => {
    const days = [
      notSuggested(freeDay('2026-12-13')),
      freeDay('2026-12-14', full),
      freeDay('2026-12-15', {
        morning: busyWith(slotsBetween('09:30', '10:30', { suggested: false }), slotsBetween('10:30', '12:00')),
      }),
    ];

    expect(nextFreeSlot(days)).toEqual({ date: '2026-12-15', time: '10:30' });
    expect(nextFreeSlot(days.slice(0, 2))).toBeUndefined();
  });
});

describe('nextNearSlot', () => {
  it('finds the earliest free slot beside an appointment near', () => {
    const days = [
      freeDay('2026-12-14', {
        morning: busyWith(slotsBetween('10:30', '11:00', { beside: ['far'] })),
        afternoon: fullPeriod,
      }),
      freeDay('2026-12-15', { morning: busyWith(slotsBetween('10:00', '12:00', { beside: ['near'] })) }),
    ];

    expect(nextNearSlot(days, isNear)).toEqual(slot('2026-12-15', '10:00'));
  });

  it('finds a half-day without any appointment near as a whole', () => {
    const morning = busyWith(slotsBetween('08:00', '11:00', { beside: ['far'] }));

    expect(nextNearSlot([freeDay('2026-12-14', { morning })], isNear)).toEqual(slot('2026-12-14', '13:00'));
  });

  it('skips the near slots that are not suggested, and finds nothing when no free slot is near', () => {
    const morning = busyWith(slotsBetween('09:00', '12:00', { beside: ['near'], suggested: false }));
    const afternoon = busyWith(slotsBetween('13:30', '18:00', { beside: ['far'] }));

    expect(nextNearSlot([freeDay('2026-12-15', { morning, afternoon })], isNear)).toEqual({ kind: 'none' });
  });

  it('finds a near slot before the later roads are known, but not while an earlier slot may be near', () => {
    const known = (roads: Record<string, boolean>) => (customerId: string) => roads[customerId];
    // Monday: 10:30 is free before "near" at 11:00; Tuesday: "later", whose road is not known yet.
    const nearFirst = [
      freeDay('2026-12-14', {
        morning: busyWith(slotsBetween('10:30', '11:00', { beside: ['near'] })),
        afternoon: fullPeriod,
      }),
      freeDay('2026-12-15', { morning: busyWith(slotsBetween('08:00', '09:00', { beside: ['later'] })) }),
    ];
    // Monday: 10:30 is free before "unsure" at 11:00, and 13:30 after "near" at 13:00.
    const unsureFirst = [
      freeDay('2026-12-14', {
        morning: busyWith(slotsBetween('10:30', '11:00', { beside: ['unsure'] })),
        afternoon: busyWith(slotsBetween('13:30', '14:00', { beside: ['near'] })),
      }),
    ];

    expect(nextNearSlot(nearFirst, known({ near: true }))).toEqual(slot('2026-12-14', '10:30'));
    expect(nextNearSlot(unsureFirst, known({ near: true }))).toEqual({ kind: 'unknown' });
    expect(nextNearSlot(unsureFirst, known({ near: true, unsure: false }))).toEqual(slot('2026-12-14', '13:30'));
  });
});

describe('the customers whose road is asked', () => {
  it('lists those beside a free slot once each, in the order of the slots, or only beside those suggested', () => {
    const days = [
      freeDay('2026-12-15', {
        morning: busyWith(
          slotsBetween('08:00', '09:00', { beside: ['zoe'], suggested: false }),
          slotsBetween('10:00', '11:00', { beside: ['paul', 'ines'] }),
        ),
      }),
      freeDay('2026-12-16', { morning: busyWith(slotsBetween('08:00', '09:00', { beside: ['ines'] })) }),
    ];

    expect(customersBesideFreeSlots(days)).toEqual(['zoe', 'paul', 'ines']);
    expect(customersBesideSuggestedSlots(days)).toEqual(['paul', 'ines']);
  });
});
