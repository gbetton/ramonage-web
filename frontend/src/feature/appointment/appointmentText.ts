import type { TFunction } from 'i18next';
import { hoursText, timeText } from '../../common/dateText';
import { distanceText } from '../location/distanceText';
import type { Travel } from '../planning/usePlanningSettings';

const dayOnly = new Intl.DateTimeFormat('fr-FR', { day: 'numeric' });
const dayAndMonth = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long' });
const shortDate = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});
const shortDayAndMonth = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short' });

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

/** "14 mars", "20 déc.": the day of a recent or coming event, in a list. */
export function shortDayAndMonthText(date: Date): string {
  return shortDayAndMonth.format(date);
}

/** "jeu. 10 déc. 2026": the day of an appointment, in a list. */
export function shortDateText(date: Date): string {
  return shortDate.format(date);
}

/** "jeu. 10 déc. 2026, 9 h": the day and the start of an appointment. */
export function dateAndTime(t: TFunction, date: Date): string {
  return t('appointments.dateAndTime', { date: shortDateText(date), time: timeText(t, date) });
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
