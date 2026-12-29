import type { TFunction } from 'i18next';

// Where the visits take place, wherever the customer reads the page.
const timeZone = 'Europe/Paris';
const longDate = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  timeZone,
});
const time = new Intl.DateTimeFormat('fr-FR', { hour: 'numeric', minute: '2-digit', timeZone });
const month = new Intl.DateTimeFormat('fr-FR', { month: 'long', timeZone });
const day = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', timeZone });

function capitalized(text: string): string {
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "Jeudi 14 janvier 2027 à 9 h", "Mardi 13 janvier 2026 à 14 h 30": when a visit starts. */
export function visitText(t: TFunction, date: Date): string {
  const parts = Object.fromEntries(time.formatToParts(date).map(({ type, value }) => [type, value]));
  const hours = Number(parts.hour);
  const start =
    parts.minute === '00'
      ? t('appointments.time.hours', { hours })
      : t('appointments.time.hoursMinutes', { hours, minutes: parts.minute });
  return t('customerSpace.visit', { date: capitalized(longDate.format(date)), time: start });
}

/** "Janvier" and "14": the page of a calendar. */
export function calendarPage(date: Date): { month: string; day: string } {
  return { month: capitalized(month.format(date)), day: day.format(date) };
}
