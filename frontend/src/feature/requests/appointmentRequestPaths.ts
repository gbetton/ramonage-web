export const APPOINTMENT_REQUESTS_PATH = '/demandes-de-rendez-vous';

/**
 * An appointment request in the agenda, with the slot chosen, from 1 for the first choice, and the week shown, by its
 * Monday (YYYY-MM-DD), when it is not the one of that slot.
 */
export function requestCalendarPath(id: string, slot?: number, week?: string): string {
  const params = new URLSearchParams();
  if (slot !== undefined) {
    params.set('creneau', String(slot));
  }
  if (week !== undefined) {
    params.set('semaine', week);
  }
  const query = params.toString();
  return `${APPOINTMENT_REQUESTS_PATH}/${id}${query === '' ? '' : `?${query}`}`;
}
