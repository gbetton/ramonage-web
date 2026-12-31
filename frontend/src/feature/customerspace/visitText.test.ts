import { t } from 'i18next';
import { describe, expect, it } from 'vitest';
import { calendarPage, slotText, visitInSentence, visitText, visitTextInYear, visitYear } from './visitText';

describe('visitText', () => {
  it.each([
    ['2027-01-14T08:00:00Z', 'Jeudi 14 janvier 2027 à 9\u00a0h'],
    ['2026-07-01T12:30:00Z', 'Mercredi 1 juillet 2026 à 14\u00a0h\u00a030'],
  ])('gives the day and the time of %s in France', (startsAt, expected) => {
    expect(visitText(t, new Date(startsAt))).toBe(expected);
  });
});

describe('visitInSentence', () => {
  it('starts in lower case', () => {
    expect(visitInSentence(t, new Date('2027-01-14T08:00:00Z'))).toBe('jeudi 14 janvier 2027 à 9\u00a0h');
  });
});

describe('visitTextInYear and visitYear', () => {
  it('give the day and the year apart, in France', () => {
    const newYear = new Date('2025-12-31T23:30:00Z');
    expect(visitTextInYear(t, newYear)).toBe('Jeudi 1 janvier à 0\u00a0h\u00a030');
    expect(visitYear(newYear)).toBe('2026');
  });
});

describe('slotText', () => {
  it('gives the day, the start and the end in France', () => {
    const slot = { startsAt: '2027-01-14T08:00:00Z', endsAt: '2027-01-14T10:30:00Z' };
    expect(slotText(t, slot)).toBe('Jeudi 14 janvier 2027 de 9\u00a0h à 11\u00a0h\u00a030');
  });
});

describe('calendarPage', () => {
  it('gives the month and the day in France', () => {
    expect(calendarPage(new Date('2027-01-31T23:30:00Z'))).toEqual({ month: 'Février', day: '1' });
  });
});
