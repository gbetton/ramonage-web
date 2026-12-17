const time = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit' });
const dayAndMonth = new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: '2-digit' });

/** "04/12 10:42": the date of an operation in the table. */
export function shortDateTime(iso: string): string {
  const date = new Date(iso);
  return `${dayAndMonth.format(date)} ${time.format(date)}`;
}
