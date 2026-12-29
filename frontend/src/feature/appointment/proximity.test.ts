import { describe, expect, it } from 'vitest';
import { defaultWorkingHours as hours } from '../workinghours/workingHoursFixtures';
import { daySegments } from './daySegments';
import { customersBesideFreeSlots, nearSlots, periodsProximity } from './proximity';
import type { Appointment } from './useAppointments';

const thursday = new Date(2026, 11, 10);

/** An appointment of Thursday 10 December 2026 at the given hour in Paris, for the given customer. */
function at(hoursOfDay: number, minutes: number, durationMinutes: number, customerId: string): Appointment {
  return {
    id: `${customerId}-${String(hoursOfDay)}`,
    customer: {
      id: customerId,
      lastName: customerId,
      phone: '06 12 34 56 78',
      address: '1 Rue des Lilas 74000 Annecy',
    },
    startsAt: new Date(2026, 11, 10, hoursOfDay, minutes).toISOString(),
    durationMinutes,
    services: ['chimney-sweeping'],
  };
}

/** Only the appointments of the customer "near" are near. */
const isNear = (customerId: string) => customerId === 'near';

function segmentsOf(appointments: Appointment[]) {
  return daySegments(thursday, hours, appointments);
}

/** The near free slots, as "09:30". */
function nearTimes(appointments: Appointment[]) {
  const segments = segmentsOf(appointments);
  const near = nearSlots(segments, hours, isNear);
  return segments.flatMap((segment) => (segment.kind === 'free' && near.has(segment.start) ? [segment.time] : []));
}

describe('nearSlots', () => {
  it('finds the free slots whose previous or next appointment of the half-day is near', () => {
    expect(nearTimes([at(9, 0, 60, 'near'), at(11, 0, 30, 'far'), at(17, 30, 30, 'far')])).toEqual([
      '08:00',
      '08:30',
      '10:00',
      '10:30',
    ]);
  });

  it('looks only at the nearest appointment on each side', () => {
    const afternoon = at(17, 30, 30, 'far');
    expect(nearTimes([at(8, 30, 30, 'far'), at(10, 0, 60, 'near'), afternoon])).toEqual([
      '09:00',
      '09:30',
      '11:00',
      '11:30',
    ]);
    expect(nearTimes([at(9, 0, 30, 'near'), at(10, 0, 30, 'far'), afternoon])).toEqual(['08:00', '08:30', '09:30']);
  });

  it('does not look past the break, and finds every free slot near in a half-day without any appointment', () => {
    expect(nearTimes([at(11, 0, 60, 'far')])).toEqual([
      '13:00',
      '13:30',
      '14:00',
      '14:30',
      '15:00',
      '15:30',
      '16:00',
      '16:30',
      '17:00',
      '17:30',
    ]);
  });

  it('finds every free slot near on a day without any appointment', () => {
    expect(nearTimes([])).toHaveLength(8 + 10);
    expect(periodsProximity(segmentsOf([]), hours, isNear)).toEqual({ morning: 'near', afternoon: 'near' });
  });
});

describe('customersBesideFreeSlots', () => {
  it('gives the customers of the half-days with a free slot, and none of a full half-day', () => {
    const segments = segmentsOf([at(9, 0, 60, 'morning'), at(13, 0, 300, 'full')]);

    expect(customersBesideFreeSlots(segments, hours)).toEqual(['morning']);
  });

  it('gives only the customers of the appointments just before or after a free slot', () => {
    // From 10 h to 12 h, the morning's end: the appointment of 10 h 30 has another before and after it.
    const segments = segmentsOf([at(10, 0, 30, 'before'), at(10, 30, 60, 'between'), at(11, 30, 30, 'after')]);

    expect(customersBesideFreeSlots(segments, hours)).toEqual(['before']);
  });
});

describe('periodsProximity', () => {
  it('tells for each half-day whether a free slot is near, none is, or none is free', () => {
    expect(periodsProximity(segmentsOf([at(9, 0, 60, 'near'), at(14, 0, 60, 'far')]), hours, isNear)).toEqual({
      morning: 'near',
      afternoon: 'far',
    });
    expect(periodsProximity(segmentsOf([at(13, 0, 300, 'near')]), hours, isNear)).toEqual({
      morning: 'near',
      afternoon: 'full',
    });
    expect(periodsProximity(segmentsOf([at(14, 0, 60, 'far')]), hours, isNear)).toEqual({
      morning: 'near',
      afternoon: 'far',
    });
  });
});
