import { describe, expect, it } from 'vitest';
import { absencesOf } from './absenceSlots';
import type { Absence } from './useAbsences';

const training: Absence = { id: 'a1', date: '2026-12-10', start: '10:30', end: '11:30', text: 'Formation' };
const holiday: Absence = { id: 'a2', date: '2026-12-21' };

describe('absenceSlots', () => {
  it('keeps the absences of the day', () => {
    expect(absencesOf(new Date(2026, 11, 10), [training, holiday])).toEqual([training]);
  });
});
