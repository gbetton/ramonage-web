import { describe, expect, it } from 'vitest';
import { fromMinutes, halfHours, periodsOf, toMinutes, WORK_TIMES, workingHoursError } from './workingHours';

const hours = (morning: [string, string], afternoon: [string, string]) => ({
  morning: { start: morning[0], end: morning[1] },
  afternoon: { start: afternoon[0], end: afternoon[1] },
});

describe('workingHours', () => {
  it('counts the times in minutes of the day', () => {
    expect(toMinutes('08:30')).toBe(510);
    expect(fromMinutes(510)).toBe('08:30');
    expect(fromMinutes(13 * 60)).toBe('13:00');
  });

  it('gives every half hour of a period', () => {
    expect(halfHours('12:00', '13:30')).toEqual(['12:00', '12:30', '13:00', '13:30']);
    expect(WORK_TIMES[0]).toBe('06:00');
    expect(WORK_TIMES.at(-1)).toBe('22:00');
    expect(WORK_TIMES).toHaveLength(33);
  });

  it('gives the periods in minutes', () => {
    expect(periodsOf(hours(['08:00', '12:00'], ['13:30', '18:00']))).toEqual([
      { start: 480, end: 720 },
      { start: 810, end: 1080 },
    ]);
  });

  it('accepts a morning before the afternoon, even without a break', () => {
    expect(workingHoursError(hours(['08:00', '12:00'], ['13:00', '18:00']))).toBeNull();
    expect(workingHoursError(hours(['08:00', '12:00'], ['12:00', '18:00']))).toBeNull();
  });

  it('refuses a period that does not end after it starts, or a morning after the afternoon', () => {
    expect(workingHoursError(hours(['12:00', '12:00'], ['13:00', '18:00']))).toBe('period');
    expect(workingHoursError(hours(['08:00', '12:00'], ['18:00', '13:00']))).toBe('period');
    expect(workingHoursError(hours(['08:00', '13:30'], ['13:00', '18:00']))).toBe('overlap');
  });
});
