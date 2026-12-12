import { describe, expect, it } from 'vitest';
import i18n from '../../i18n/i18n';
import {
  absenceDateText,
  absenceDetails,
  absenceFormValues,
  absenceTimesText,
  emptyAbsenceForm,
  endTimes,
  isAbsenceChanged,
  START_TIMES,
  validateAbsence,
} from './absenceForm';

const t = i18n.t.bind(i18n);

describe('absenceForm', () => {
  it('starts with a whole day', () => {
    expect(emptyAbsenceForm('2026-12-10')).toEqual({ date: '2026-12-10', kind: 'day', start: '', end: '', text: '' });
  });

  it('fills the form with an absence', () => {
    expect(
      absenceFormValues({ id: 'a1', date: '2026-12-10', start: '10:30', end: '11:30', text: 'Formation' }),
    ).toEqual({ date: '2026-12-10', kind: 'slot', start: '10:30', end: '11:30', text: 'Formation' });
    expect(absenceFormValues({ id: 'a2', date: '2026-12-21' })).toEqual({
      date: '2026-12-21',
      kind: 'day',
      start: '',
      end: '',
      text: '',
    });
  });

  it('needs a date, and for a slot a start and a later end', () => {
    const slot = { date: '2026-12-10', kind: 'slot' as const, start: '', end: '', text: '' };

    expect(validateAbsence({ ...slot, kind: 'day', date: '' })).toEqual({ date: 'date' });
    expect(validateAbsence(slot)).toEqual({ start: 'start', end: 'end' });
    expect(validateAbsence({ ...slot, start: '11:30', end: '10:30' })).toEqual({ end: 'endOrder' });
    expect(validateAbsence({ ...slot, start: '10:30', end: '11:30' })).toEqual({});
    // A whole day ignores the times.
    expect(validateAbsence({ ...slot, kind: 'day', start: '11:30', end: '10:30' })).toEqual({});
  });

  it('sends no times for a whole day, and no text when empty', () => {
    expect(absenceDetails({ date: '2026-12-21', kind: 'day', start: '10:30', end: '11:30', text: '  ' })).toEqual({
      date: '2026-12-21',
    });
    expect(
      absenceDetails({ date: '2026-12-10', kind: 'slot', start: '10:30', end: '11:30', text: ' Formation ' }),
    ).toEqual({ date: '2026-12-10', start: '10:30', end: '11:30', text: 'Formation' });
  });

  it('tells whether the form was changed', () => {
    const initial = emptyAbsenceForm('2026-12-10');

    expect(isAbsenceChanged(initial, initial)).toBe(false);
    expect(isAbsenceChanged({ ...initial, text: 'Congés' }, initial)).toBe(true);
  });

  it('offers the half hours of the working hours, the ends after the start', () => {
    expect(START_TIMES[0]).toBe('06:00');
    expect(START_TIMES.at(-1)).toBe('21:30');
    expect(endTimes('21:00')).toEqual(['21:30', '22:00']);
    expect(endTimes('')[0]).toBe('06:30');
  });

  it('writes the times and the day of an absence', () => {
    expect(absenceTimesText(t, { date: '2026-12-10', start: '10:30', end: '11:00' })).toBe('10 h 30 – 11 h');
    expect(absenceTimesText(t, { date: '2026-12-21' })).toBe('Journée entière');
    expect(absenceDateText('2026-12-10')).toBe('jeu. 10 déc. 2026');
  });
});
