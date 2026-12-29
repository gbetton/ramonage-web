import { inFrance } from '../../common/franceTime';
import { CUSTOMERS_PATH } from '../customer/customerPaths';
import type { Appointment } from './useAppointments';
import { mondayOf, toIsoDate } from '../../common/week';

export const APPOINTMENTS_PATH = '/rendez-vous';

/**
 * The agenda on the week of the given Monday (YYYY-MM-DD), with the day chosen in its calendar and an appointment
 * selected, if given.
 */
export function appointmentsPath({
  week,
  day,
  id,
}: { week?: string; day?: string | undefined; id?: string } = {}): string {
  const params = new URLSearchParams();
  if (week !== undefined) {
    params.set('semaine', week);
  }
  if (day !== undefined) {
    params.set('jour', day);
  }
  if (id !== undefined) {
    params.set('rdv', id);
  }
  const query = params.toString();
  return query === '' ? APPOINTMENTS_PATH : `${APPOINTMENTS_PATH}?${query}`;
}

/** The appointments of a customer, past and upcoming. */
export function customerAppointmentsPath(customerId: string): string {
  return `${CUSTOMERS_PATH}/${customerId}${APPOINTMENTS_PATH}`;
}

/** The agenda that shows a saved appointment: its week, with it selected. */
export function savedAppointmentPath(appointment: Pick<Appointment, 'id' | 'startsAt'>): string {
  return appointmentsPath({ week: toIsoDate(mondayOf(inFrance(appointment.startsAt))), id: appointment.id });
}
