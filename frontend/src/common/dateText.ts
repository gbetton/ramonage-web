import type { TFunction } from 'i18next';

const weekday = new Intl.DateTimeFormat('fr-FR', { weekday: 'short' });
const longDay = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
const longDate = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
const monthAndYear = new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric' });

/** "lun.": the day of a column of the agenda. */
export function shortWeekday(date: Date): string {
  return weekday.format(date);
}

/** "Lundi 7 décembre": the day of an appointment. */
export function dayTitle(date: Date): string {
  const text = longDay.format(date);
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "jeudi 10 décembre 2026": a day of the calendar, read out in full. */
export function longDateText(date: Date): string {
  return longDate.format(date);
}

/** "Décembre 2026": the month of the calendar. */
export function monthText(date: Date): string {
  const text = monthAndYear.format(date);
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "9 h", "9 h 05": a time of the agenda. */
export function timeText(t: TFunction, date: Date): string {
  return hoursText(t, date.getHours(), date.getMinutes());
}

/** "8 h": an hour of the agenda, or "9 h 30" with minutes. */
export function hoursText(t: TFunction, hours: number, minutes = 0): string {
  return minutes === 0
    ? t('appointments.time.hours', { hours })
    : t('appointments.time.hoursMinutes', { hours, minutes: String(minutes).padStart(2, '0') });
}
