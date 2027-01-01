import { useSearchParams } from 'react-router';

const PARAMETER = 'pour';
const APPOINTMENT = 'rendez-vous';

/** The address at [path] for someone who wants an appointment; the back end reads the same (CustomerGoogleSignIn). */
export function forAppointment(path: string): string {
  return `${path}?${PARAMETER}=${APPOINTMENT}`;
}

/**
 * Whether the page was opened to get an appointment, and how to keep it from one page to the next, so that a customer
 * who signs in on the way reaches the free slots, and so that "Retour" goes back the same way.
 */
export function useAppointmentPurpose() {
  const [searchParams] = useSearchParams();
  const wantsAppointment = searchParams.get(PARAMETER) === APPOINTMENT;
  return {
    wantsAppointment,
    keepPurpose: (path: string) => (wantsAppointment ? forAppointment(path) : path),
  };
}
