const time = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit' });
const dayAndMonth = new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: '2-digit' });

function sameDay(a: Date, b: Date): boolean {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

/** "04/12 10:42": the date of an operation in the table. */
export function shortDateTime(iso: string): string {
  const date = new Date(iso);
  return `${dayAndMonth.format(date)} ${time.format(date)}`;
}

/** When an operation happened, relative to [now]: today, yesterday, or its date; with its time. */
export function relativeDay(
  iso: string,
  now: Date,
): { day: 'today' | 'yesterday' | 'date'; date: string; time: string } {
  const date = new Date(iso);
  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  const day = sameDay(date, now) ? 'today' : sameDay(date, yesterday) ? 'yesterday' : 'date';
  return { day, date: dayAndMonth.format(date), time: time.format(date) };
}
