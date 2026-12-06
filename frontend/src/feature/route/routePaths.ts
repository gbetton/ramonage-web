import { APPOINTMENTS_PATH } from '../appointment/appointmentPaths';

export const ROUTE_PATH = `${APPOINTMENTS_PATH}/tournee/:day`;

/** The route of a day (YYYY-MM-DD). */
export function routePath(day: string): string {
  return `${APPOINTMENTS_PATH}/tournee/${day}`;
}
