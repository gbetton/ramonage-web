import { describe, expect, it } from 'vitest';
import { defaultWorkingHours as hours } from '../workinghours/workingHoursFixtures';
import { dayAvailability } from './availability';

const thursday = new Date(2026, 11, 10);

/** An appointment of Thursday 10 December 2026, at the given time in Paris. */
function at(
  hoursOfDay: number,
  minutes: number,
  durationMinutes: number,
  id = `${String(hoursOfDay)}-${String(minutes)}`,
) {
  return { id, startsAt: new Date(2026, 11, 10, hoursOfDay, minutes).toISOString(), durationMinutes };
}

describe('dayAvailability', () => {
  it('finds a free morning and afternoon on a day without appointments', () => {
    expect(dayAvailability(thursday, hours, [])).toEqual({ morning: 'free', afternoon: 'free', full: false });
  });

  it('tells which period already has appointments, counting only those of the day', () => {
    const otherDay = { id: 'other', startsAt: new Date(2026, 11, 11, 14).toISOString(), durationMinutes: 60 };

    expect(dayAvailability(thursday, hours, [at(9, 0, 60), otherDay])).toEqual({
      morning: 'busy',
      afternoon: 'free',
      full: false,
    });
    // An appointment over the break takes from both periods.
    expect(dayAvailability(thursday, hours, [at(11, 30, 120)])).toMatchObject({ morning: 'busy', afternoon: 'busy' });
    // Outside the working hours, it takes nothing.
    expect(dayAvailability(thursday, hours, [at(12, 0, 60), at(19, 0, 60)])).toMatchObject({
      morning: 'free',
      afternoon: 'free',
    });
  });

  it('finds a full period, and a full day when both are', () => {
    expect(dayAvailability(thursday, hours, [at(8, 0, 240)])).toEqual({
      morning: 'full',
      afternoon: 'free',
      full: false,
    });
    expect(dayAvailability(thursday, hours, [at(8, 0, 240), at(13, 0, 180), at(16, 0, 120)])).toEqual({
      morning: 'full',
      afternoon: 'full',
      full: true,
    });
  });

  it('does not count the appointment being changed', () => {
    expect(dayAvailability(thursday, hours, [at(8, 0, 240, 'changed')], 'changed').morning).toBe('free');
  });
});
