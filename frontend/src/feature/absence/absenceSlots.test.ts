import { describe, expect, it } from 'vitest';
import { absenceAt, absencesOf } from './absenceSlots';
import type { Absence } from './useAbsences';

const training: Absence = { id: 'a1', date: '2026-12-10', start: '10:30', end: '11:30', text: 'Formation' };
const holiday: Absence = { id: 'a2', date: '2026-12-21' };

describe('absenceSlots', () => {
  it('keeps the absences of the day', () => {
    expect(absencesOf(new Date(2026, 11, 10), [training, holiday])).toEqual([training]);
  });

  it('finds the absence of a half hour: within its slot, its end excluded', () => {
    expect(absenceAt([training], 10 * 60)).toBeUndefined();
    expect(absenceAt([training], 10 * 60 + 30)).toBe(training);
    expect(absenceAt([training], 11 * 60)).toBe(training);
    expect(absenceAt([training], 11 * 60 + 30)).toBeUndefined();
  });

  it('covers the whole day for an absence without times', () => {
    expect(absenceAt([holiday], 8 * 60)).toBe(holiday);
    expect(absenceAt([holiday], 17 * 60 + 30)).toBe(holiday);
  });
});
