import { describe, expect, it } from 'vitest';
import { defaultWorkingHours as hours } from '../workinghours/workingHoursFixtures';
import { daySegments } from './daySegments';
import type { Appointment } from './useAppointments';

const thursday = new Date(2026, 11, 10);
const customer = { id: 'c1', lastName: 'Durand', phone: '06 12 34 56 78', address: '12 Rue des Lilas 74000 Annecy' };

/** An appointment of Thursday 10 December 2026, at the given time in Paris. */
function at(hoursOfDay: number, minutes: number, durationMinutes: number, id = 'a1'): Appointment {
  return {
    id,
    customer,
    startsAt: new Date(2026, 11, 10, hoursOfDay, minutes).toISOString(),
    durationMinutes,
    services: ['chimney-sweeping'],
  };
}

/** The segments, shortened to "kind start-end" in minutes of the day. */
function kinds(appointments: Appointment[], exceptId?: string) {
  return daySegments(thursday, hours, appointments, exceptId).map(
    ({ kind, start, end }) => `${kind} ${String(start)}-${String(end)}`,
  );
}

describe('daySegments', () => {
  it('lists the free slots of the working hours, with the break between them', () => {
    const segments = daySegments(thursday, hours, []);

    expect(segments).toHaveLength(8 + 1 + 10);
    expect(segments[0]).toEqual({ kind: 'free', start: 480, end: 510, time: '08:00' });
    expect(segments[8]).toEqual({ kind: 'break', start: 720, end: 780 });
    expect(segments.at(-1)).toEqual({ kind: 'free', start: 1050, end: 1080, time: '17:30' });
  });

  it('shows each appointment of the day as one segment over its slots', () => {
    const visit = at(9, 0, 90);
    const otherDay = { ...at(9, 0, 60, 'other'), startsAt: new Date(2026, 11, 11, 9).toISOString() };

    const segments = daySegments(thursday, hours, [visit, otherDay]);

    expect(segments.slice(1, 4)).toEqual([
      { kind: 'free', start: 510, end: 540, time: '08:30' },
      { kind: 'appointment', start: 540, end: 630, appointment: visit },
      { kind: 'free', start: 630, end: 660, time: '10:30' },
    ]);
  });

  it('widens the day to the appointments outside the working hours', () => {
    expect(kinds([at(7, 0, 30, 'early'), at(11, 30, 60, 'break'), at(19, 0, 60, 'late')])).toEqual([
      'appointment 420-450',
      'outside 450-480',
      'free 480-510',
      'free 510-540',
      'free 540-570',
      'free 570-600',
      'free 600-630',
      'free 630-660',
      'free 660-690',
      'appointment 690-750',
      'break 750-780',
      'free 780-810',
      'free 810-840',
      'free 840-870',
      'free 870-900',
      'free 900-930',
      'free 930-960',
      'free 960-990',
      'free 990-1020',
      'free 1020-1050',
      'free 1050-1080',
      'outside 1080-1140',
      'appointment 1140-1200',
    ]);
  });

  it('leaves out the appointment being changed', () => {
    expect(kinds([at(8, 0, 30, 'changed')], 'changed')[0]).toBe('free 480-510');
  });
});
