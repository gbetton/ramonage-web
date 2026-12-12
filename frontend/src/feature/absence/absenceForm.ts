import type { TFunction } from 'i18next';
import { hoursText } from '../appointment/appointmentText';
import { parseIsoDate } from '../appointment/week';
import { toMinutes, WORK_TIMES } from '../workinghours/workingHours';
import type { Absence, AbsenceDetails } from './useAbsences';

/** What the form of an absence holds: a whole day, or a slot with its start and end ("10:30"). */
export interface AbsenceFormValues {
  date: string;
  kind: 'day' | 'slot';
  start: string;
  end: string;
  text: string;
}

/** Why a field is not valid: the key of its message in `absences.form.error`. */
export type AbsenceError = 'date' | 'start' | 'end' | 'endOrder';

export type AbsenceFormErrors = Partial<Record<'date' | 'start' | 'end', AbsenceError>>;

export const MAX_TEXT_LENGTH = 200;

export function emptyAbsenceForm(date: string): AbsenceFormValues {
  return { date, kind: 'day', start: '', end: '', text: '' };
}

export function absenceFormValues(absence: Absence): AbsenceFormValues {
  return {
    date: absence.date,
    kind: absence.start === undefined ? 'day' : 'slot',
    start: absence.start ?? '',
    end: absence.end ?? '',
    text: absence.text ?? '',
  };
}

export function validateAbsence(values: AbsenceFormValues): AbsenceFormErrors {
  const errors: AbsenceFormErrors = {};
  if (parseIsoDate(values.date) === null) {
    errors.date = 'date';
  }
  if (values.kind === 'slot') {
    if (values.start === '') {
      errors.start = 'start';
    }
    if (values.end === '') {
      errors.end = 'end';
    } else if (values.start !== '' && toMinutes(values.end) <= toMinutes(values.start)) {
      errors.end = 'endOrder';
    }
  }
  return errors;
}

/** The details sent to the back end: no times for a whole day, and no text when it is empty. */
export function absenceDetails(values: AbsenceFormValues): AbsenceDetails {
  const text = values.text.trim();
  return {
    date: values.date,
    ...(values.kind === 'slot' ? { start: values.start, end: values.end } : {}),
    ...(text === '' ? {} : { text }),
  };
}

export function isAbsenceChanged(values: AbsenceFormValues, initial: AbsenceFormValues): boolean {
  return (Object.keys(values) as (keyof AbsenceFormValues)[]).some((key) => values[key] !== initial[key]);
}

/** The starts a slot can take: every time of the working hours but the last. */
export const START_TIMES: readonly string[] = WORK_TIMES.slice(0, -1);

/** The ends of a slot that starts at [start]: every later time of the working hours. */
export function endTimes(start: string): string[] {
  return start === '' ? WORK_TIMES.slice(1) : WORK_TIMES.filter((time) => toMinutes(time) > toMinutes(start));
}

/** "10 h 30 – 11 h 30", or "Journée entière". */
export function absenceTimesText(t: TFunction, absence: AbsenceDetails): string {
  if (absence.start === undefined || absence.end === undefined) {
    return t('absences.wholeDay');
  }
  const time = (text: string) => {
    const minutes = toMinutes(text);
    return hoursText(t, Math.floor(minutes / 60), minutes % 60);
  };
  return t('appointments.timeRange', { start: time(absence.start), end: time(absence.end) });
}

const DATE_FORMAT = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});

/** "jeu. 10 déc. 2026". */
export function absenceDateText(date: string): string {
  const day = parseIsoDate(date);
  return day === null ? date : DATE_FORMAT.format(day);
}
