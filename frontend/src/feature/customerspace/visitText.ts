import type { TFunction } from 'i18next';
import type { components } from '../../api/schema';

// Where the visits take place, wherever the customer reads the page.
const timeZone = 'Europe/Paris';
const longDate = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  timeZone,
});
const dayInYear = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', timeZone });
const year = new Intl.DateTimeFormat('fr-FR', { year: 'numeric', timeZone });
const time = new Intl.DateTimeFormat('fr-FR', { hour: 'numeric', minute: '2-digit', timeZone });
const month = new Intl.DateTimeFormat('fr-FR', { month: 'long', timeZone });
const day = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', timeZone });

function capitalized(text: string): string {
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "9 h", "14 h 30", never cut at the end of a line. */
function hourText(t: TFunction, date: Date): string {
  const parts = Object.fromEntries(time.formatToParts(date).map(({ type, value }) => [type, value]));
  const hours = Number(parts.hour);
  const text =
    parts.minute === '00'
      ? t('appointments.time.hours', { hours })
      : t('appointments.time.hoursMinutes', { hours, minutes: parts.minute });
  return text.replaceAll(' ', '\u00a0');
}

/** "jeudi 14 janvier 2027 à 9 h": when a visit starts, within a sentence. */
export function visitInSentence(t: TFunction, date: Date): string {
  return t('customerSpace.visit', { date: longDate.format(date), time: hourText(t, date) });
}

/** "Jeudi 14 janvier 2027 à 9 h", "Mardi 13 janvier 2026 à 14 h 30": when a visit starts. */
export function visitText(t: TFunction, date: Date): string {
  return capitalized(visitInSentence(t, date));
}

/** "Mardi 13 janvier à 14 h 30": when a visit starts, under its year. */
export function visitTextInYear(t: TFunction, date: Date): string {
  return capitalized(t('customerSpace.visit', { date: dayInYear.format(date), time: hourText(t, date) }));
}

/** "2026": the year of a visit. */
export function visitYear(date: Date): string {
  return year.format(date);
}

/** "Jeudi 14 janvier 2027 de 9 h à 10 h": a slot, from its start to its end. */
export function slotText(t: TFunction, { startsAt, endsAt }: components['schemas']['SpaceSlot']): string {
  const start = new Date(startsAt);
  return t('customerSpace.slot', {
    date: capitalized(longDate.format(start)),
    start: hourText(t, start),
    end: hourText(t, new Date(endsAt)),
  });
}

/** "Janvier" and "14": the page of a calendar. */
export function calendarPage(date: Date): { month: string; day: string } {
  return { month: capitalized(month.format(date)), day: day.format(date) };
}
