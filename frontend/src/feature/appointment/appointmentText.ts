import type { TFunction } from 'i18next';
import { distanceText } from '../location/distanceText';
import type { Travel } from '../planning/usePlanningSettings';

const weekday = new Intl.DateTimeFormat('fr-FR', { weekday: 'short' });
const longDay = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
const dayOnly = new Intl.DateTimeFormat('fr-FR', { day: 'numeric' });
const dayAndMonth = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long' });
const shortDate = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});
const shortDayAndMonth = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short' });

/** "lun.": the day of a column of the agenda. */
export function shortWeekday(date: Date): string {
  return weekday.format(date);
}

/** "Lundi 7 décembre": the day of an appointment. */
export function dayTitle(date: Date): string {
  const text = longDay.format(date);
  return text.charAt(0).toUpperCase() + text.slice(1);
}

const longDate = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
const monthAndYear = new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric' });

/** "jeudi 10 décembre 2026": a day of the calendar, read out in full. */
export function longDateText(date: Date): string {
  return longDate.format(date);
}

/** "Décembre 2026": the month of the calendar. */
export function monthText(date: Date): string {
  const text = monthAndYear.format(date);
  return text.charAt(0).toUpperCase() + text.slice(1);
}

const suggestedDay = new Intl.DateTimeFormat('fr-FR', { weekday: 'short', day: 'numeric', month: 'short' });

/** "Mar. 15 déc.": the day of a suggested slot, starting its line. */
export function suggestedDayText(date: Date): string {
  const text = suggestedDay.format(date);
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "14 mars": a day of the coming months. */
export function dayAndMonthText(date: Date): string {
  return dayAndMonth.format(date);
}

/** "jeu. 10 déc. 2026": the day of an appointment, in a list. */
export function shortDateText(date: Date): string {
  return shortDate.format(date);
}

/** "jeu. 10 déc. 2026, 9 h": the day and the start of an appointment. */
export function dateAndTime(t: TFunction, date: Date): string {
  return t('appointments.dateAndTime', { date: shortDateText(date), time: timeText(t, date) });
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

/** "8 h 00", "14 h 30": a slot ("08:00") in the list of times. */
export function slotText(t: TFunction, time: string): string {
  const [hours = '', minutes = ''] = time.split(':');
  return t('appointments.time.hoursMinutes', { hours: Number(hours), minutes });
}

/** "45 min", "1 h", "1 h 30": how long an appointment lasts. */
export function durationText(t: TFunction, totalMinutes: number): string {
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  if (hours === 0) {
    return t('appointments.time.minutes', { minutes });
  }
  return hoursText(t, hours, minutes);
}

/** "25 min" under an hour, by the minute, at least 1; "1 h 05" beyond: a driving time. */
export function travelTimeText(t: TFunction, seconds: number): string {
  return durationText(t, Math.max(1, Math.round(seconds / 60)));
}

/** The length of the road or its driving time, as the administrator's planning settings say: "12 km" or "18 min". */
export function roadText(t: TFunction, travel: Travel, road: { meters: number; seconds: number }): string {
  return travel === 'time' ? travelTimeText(t, road.seconds) : distanceText(t, road.meters);
}

/** "7–12 déc.", or "30 nov. – 5 déc." when the week spans two months: the year is left out. */
export function weekText(t: TFunction, first: Date, last: Date): string {
  if (first.getMonth() === last.getMonth()) {
    return t('appointments.week', { first: dayOnly.format(first), last: shortDayAndMonth.format(last) });
  }
  return t('appointments.weekAcrossMonths', {
    first: shortDayAndMonth.format(first),
    last: shortDayAndMonth.format(last),
  });
}

/** "Annecy": the town of a French address, after its postcode, or the whole address without one. */
export function townOf(address: string): string {
  const match = /\b\d{5}\s+(.+)$/.exec(address.trim());
  return match?.[1] ?? address;
}
