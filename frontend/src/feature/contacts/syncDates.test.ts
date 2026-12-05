import { describe, expect, it } from 'vitest';
import { relativeDay, shortDateTime } from './syncDates';

describe('syncDates', () => {
  // Local times, so that the tests do not depend on the time zone of the machine.
  const now = new Date(2026, 11, 4, 18, 0);

  it('gives the day and month, and the time, of an operation', () => {
    expect(shortDateTime(new Date(2026, 11, 4, 10, 42).toISOString())).toBe('04/12 10:42');
  });

  it('says today, yesterday, or the date', () => {
    expect(relativeDay(new Date(2026, 11, 4, 10, 42).toISOString(), now)).toEqual({
      day: 'today',
      date: '04/12',
      time: '10:42',
    });
    expect(relativeDay(new Date(2026, 11, 3, 23, 5).toISOString(), now).day).toBe('yesterday');
    expect(relativeDay(new Date(2026, 11, 1, 9, 0).toISOString(), now)).toEqual({
      day: 'date',
      date: '01/12',
      time: '09:00',
    });
  });

  it('counts yesterday across a month', () => {
    expect(relativeDay(new Date(2026, 10, 30, 12, 0).toISOString(), new Date(2026, 11, 1, 8, 0)).day).toBe('yesterday');
  });
});
