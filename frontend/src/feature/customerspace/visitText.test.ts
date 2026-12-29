import { t } from 'i18next';
import { describe, expect, it } from 'vitest';
import { calendarPage, visitText } from './visitText';

describe('visitText', () => {
  it.each([
    ['2027-01-14T08:00:00Z', 'Jeudi 14 janvier 2027 à 9 h'],
    ['2026-07-01T12:30:00Z', 'Mercredi 1 juillet 2026 à 14 h 30'],
  ])('gives the day and the time of %s in France', (startsAt, expected) => {
    expect(visitText(t, new Date(startsAt))).toBe(expected);
  });
});

describe('calendarPage', () => {
  it('gives the month and the day in France', () => {
    expect(calendarPage(new Date('2027-01-31T23:30:00Z'))).toEqual({ month: 'Février', day: '1' });
  });
});
