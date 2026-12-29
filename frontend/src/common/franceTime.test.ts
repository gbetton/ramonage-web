import { afterEach, describe, expect, it, vi } from 'vitest';
import { fromFrance, inFrance } from './franceTime';

describe('franceTime', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it.each(['Europe/Paris', 'America/New_York', 'Asia/Tokyo', 'Pacific/Auckland'])(
    'follows the clock in France from a browser in %s, on both sides of the changes of the clocks',
    (zone) => {
      vi.stubEnv('TZ', zone);
      const cases = [
        ['2026-12-07T08:00:00.000Z', new Date(2026, 11, 7, 9)],
        ['2026-07-06T22:30:00.000Z', new Date(2026, 6, 7, 0, 30)],
        // The Saturday before summer time and the Monday after, then the same for winter time.
        ['2027-03-27T08:00:00.000Z', new Date(2027, 2, 27, 9)],
        ['2027-03-29T07:00:00.000Z', new Date(2027, 2, 29, 9)],
        ['2026-10-24T07:00:00.000Z', new Date(2026, 9, 24, 9)],
        ['2026-10-26T08:00:00.000Z', new Date(2026, 9, 26, 9)],
        // The nights of the changes, just after them.
        ['2027-03-28T01:00:00.000Z', new Date(2027, 2, 28, 3)],
        ['2026-10-25T02:00:00.000Z', new Date(2026, 9, 25, 3)],
      ] as const;
      for (const [moment, clock] of cases) {
        expect(inFrance(moment)).toEqual(clock);
        expect(fromFrance(clock).toISOString()).toBe(moment);
      }
    },
  );
});
