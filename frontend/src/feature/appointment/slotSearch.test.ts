import { describe, expect, it } from 'vitest';
import type { Absence } from '../absence/useAbsences';
import { defaultWorkingHours as hours } from '../workinghours/workingHoursFixtures';
import { customersBesideSlots, nextFreeSlot, nextNearSlot, searchDays, searchEnd, type SlotSearch } from './slotSearch';
import type { Appointment } from './useAppointments';
import { toIsoDate } from './week';

/** Monday 14 December 2026, at 10:10: the slots of the morning before 10:30 are gone by. */
const now = new Date(2026, 11, 14, 10, 10);

/** An appointment of December 2026, on the given day at the given hour, for the given customer. */
function at(
  day: number,
  hoursOfDay: number,
  minutes: number,
  durationMinutes: number,
  customerId = 'far',
): Appointment {
  return {
    id: `${customerId}-${String(day)}-${String(hoursOfDay)}-${String(minutes)}`,
    customer: {
      id: customerId,
      lastName: customerId,
      phone: '06 39 98 00 01',
      address: '1 Rue des Lilas 74000 Annecy',
    },
    startsAt: new Date(2026, 11, day, hoursOfDay, minutes).toISOString(),
    durationMinutes,
    services: ['chimney-sweeping'],
  };
}

/** Every working half hour of the day taken, by a customer far away. */
function fullDay(day: number): Appointment[] {
  return [at(day, 8, 0, 4 * 60), at(day, 13, 0, 5 * 60)];
}

function searchOf(appointments: Appointment[], absences: Absence[] = [], changed?: Appointment): SlotSearch {
  return { now, hours, appointments, absences, changed };
}

/** The days of the next 2 weeks, enough for these tests. */
const days = searchDays(now, new Date(2026, 11, 28));

/** A near slot found. */
const slot = (date: string, time: string) => ({ kind: 'slot', slot: { date, time } });

/** Only the appointments of the customer "near" are near. */
const isNear = (customerId: string) => customerId === 'near';

describe('searchDays', () => {
  it('goes from today to the day before the end, without the Sundays', () => {
    const dates = searchDays(now, new Date(2026, 11, 22)).map(toIsoDate);

    expect(dates).toEqual([
      '2026-12-14',
      '2026-12-15',
      '2026-12-16',
      '2026-12-17',
      '2026-12-18',
      '2026-12-19',
      '2026-12-21',
    ]);
  });

  it('ends 3 months after today', () => {
    expect(toIsoDate(searchEnd(now))).toBe('2027-03-14');
  });
});

describe('nextFreeSlot', () => {
  it('starts at the next half hour of today', () => {
    expect(nextFreeSlot(days, searchOf([]))).toEqual({ date: '2026-12-14', time: '10:30' });
  });

  it('skips the appointments and the full days', () => {
    expect(nextFreeSlot(days, searchOf([...fullDay(14), at(15, 8, 0, 90)]))).toEqual({
      date: '2026-12-15',
      time: '09:30',
    });
  });

  it('skips the free slots during an absence, of a whole day or of a slot', () => {
    const absences: Absence[] = [
      { id: 'a1', date: '2026-12-14' },
      { id: 'a2', date: '2026-12-15', start: '08:00', end: '11:00' },
    ];

    expect(nextFreeSlot(days, searchOf([], absences))).toEqual({ date: '2026-12-15', time: '11:00' });
  });

  it('does not suggest the slot of the appointment being changed, but the slots around it', () => {
    const changed = at(14, 10, 30, 60);

    expect(nextFreeSlot(days, searchOf([changed], [], changed))).toEqual({ date: '2026-12-14', time: '11:30' });
  });

  it('finds nothing when every day is full', () => {
    const appointments = days.flatMap((day) => fullDay(day.getDate()));

    expect(nextFreeSlot(days, searchOf(appointments))).toBeUndefined();
  });
});

describe('nextNearSlot', () => {
  it('finds the earliest free slot beside an appointment near', () => {
    const appointments = [at(14, 11, 0, 60), at(14, 13, 0, 5 * 60), at(15, 8, 0, 60), at(15, 9, 0, 60, 'near')];

    expect(nextNearSlot(days, searchOf(appointments), isNear)).toEqual(slot('2026-12-15', '10:00'));
  });

  it('finds a half-day without any appointment near as a whole', () => {
    expect(nextNearSlot(days, searchOf([at(14, 11, 0, 60)]), isNear)).toEqual(slot('2026-12-14', '13:00'));
  });

  it('skips the near slots during an absence', () => {
    const appointments = [...fullDay(14), at(15, 8, 0, 60, 'near'), at(15, 13, 0, 5 * 60)];
    const absences: Absence[] = [{ id: 'a1', date: '2026-12-15', start: '09:00', end: '12:00' }];

    expect(nextNearSlot(days, searchOf(appointments, absences), isNear)).toEqual(slot('2026-12-16', '08:00'));
  });

  it('finds nothing when no free slot is near', () => {
    const appointments = days.flatMap((day) => [at(day.getDate(), 8, 0, 30), at(day.getDate(), 13, 0, 30)]);

    expect(nextNearSlot(days, searchOf(appointments), isNear)).toEqual({ kind: 'none' });
  });

  it('finds a near slot before the later roads are known, but not while an earlier slot may be near', () => {
    const known = (roads: Record<string, boolean>) => (customerId: string) => roads[customerId];
    // Monday: 10:30 is free before "near" at 11:00; Tuesday: "later", whose road is not known yet.
    const nearFirst = [at(14, 11, 0, 60, 'near'), at(14, 13, 0, 5 * 60), at(15, 9, 0, 60, 'later')];
    // Monday: 10:30 is free before "unsure" at 11:00, and 13:30 after "near" at 13:00.
    const unsureFirst = [at(14, 11, 0, 60, 'unsure'), at(14, 13, 0, 30, 'near'), at(14, 14, 0, 4 * 60)];

    expect(nextNearSlot(days, searchOf(nearFirst), known({ near: true }))).toEqual(slot('2026-12-14', '10:30'));
    expect(nextNearSlot(days, searchOf(unsureFirst), known({ near: true }))).toEqual({ kind: 'unknown' });
    expect(nextNearSlot(days, searchOf(unsureFirst), known({ near: true, unsure: false }))).toEqual(
      slot('2026-12-14', '13:30'),
    );
  });
});

describe('customersBesideSlots', () => {
  it('lists the customers of the half-days with a free slot, once each', () => {
    const appointments = [...fullDay(14), at(15, 9, 0, 60, 'near'), at(16, 9, 0, 60, 'near'), at(16, 13, 0, 60)];

    expect(customersBesideSlots(days, searchOf(appointments)).sort()).toEqual(['far', 'near']);
    expect(customersBesideSlots(days.slice(0, 1), searchOf(appointments))).toEqual([]);
  });
});
