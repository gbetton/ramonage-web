import { describe, expect, it } from 'vitest';
import {
  addDays,
  addMinutes,
  atTime,
  minutesOfDay,
  mondayOf,
  monthsBetween,
  parseIsoDate,
  sameDay,
  toIsoDate,
  toIsoTime,
  toOffsetDateTime,
} from './week';

describe('week', () => {
  it('reads and writes a day', () => {
    const day = parseIsoDate('2026-12-07');
    expect(day).toEqual(new Date(2026, 11, 7));
    expect(toIsoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
  });

  it.each([null, undefined, '', '2026-12-7', '2026-02-30', 'demain'])('refuses the day "%s"', (text) => {
    expect(parseIsoDate(text)).toBeNull();
  });

  it('reads a day and a time', () => {
    expect(atTime('2026-12-07', '09:30')).toEqual(new Date(2026, 11, 7, 9, 30));
    expect(atTime('2026-12-07', '')).toBeNull();
    expect(atTime('', '09:30')).toBeNull();
    expect(toIsoTime(new Date(2026, 11, 7, 9, 5))).toBe('09:05');
  });

  it('finds the Monday of a week, Sunday included', () => {
    expect(mondayOf(new Date(2026, 11, 7))).toEqual(new Date(2026, 11, 7));
    expect(mondayOf(new Date(2026, 11, 10, 15))).toEqual(new Date(2026, 11, 7));
    expect(mondayOf(new Date(2026, 11, 13, 23))).toEqual(new Date(2026, 11, 7));
    expect(mondayOf(new Date(2027, 0, 1))).toEqual(new Date(2026, 11, 28));
  });

  it('lists the months of a period, its end excluded', () => {
    expect(monthsBetween(new Date(2026, 11, 14), new Date(2027, 1, 1))).toEqual([
      new Date(2026, 11, 1),
      new Date(2027, 0, 1),
    ]);
  });

  it('counts days and minutes', () => {
    expect(addDays(new Date(2026, 11, 28), 7)).toEqual(new Date(2027, 0, 4));
    expect(addMinutes(new Date(2026, 11, 7, 23, 30), 60)).toEqual(new Date(2026, 11, 8, 0, 30));
    expect(minutesOfDay(new Date(2026, 11, 7, 9, 30))).toBe(570);
    expect(sameDay(new Date(2026, 11, 7, 0, 0), new Date(2026, 11, 7, 23, 59))).toBe(true);
    expect(sameDay(new Date(2026, 11, 7), new Date(2026, 11, 8))).toBe(false);
  });

  it('writes a moment with the offset of Paris, winter and summer', () => {
    expect(toOffsetDateTime(new Date(2026, 11, 7, 9, 30))).toBe('2026-12-07T09:30:00+01:00');
    expect(toOffsetDateTime(new Date(2026, 6, 6))).toBe('2026-07-06T00:00:00+02:00');
  });
});
