import { describe, expect, it } from 'vitest';
import { shortDateTime } from './syncDates';

describe('syncDates', () => {
  // A local time, so that the test does not depend on the time zone of the machine.
  it('gives the day and month, and the time, of an operation', () => {
    expect(shortDateTime(new Date(2026, 11, 4, 10, 42).toISOString())).toBe('04/12 10:42');
  });
});
