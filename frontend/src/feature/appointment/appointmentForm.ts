import { fromFrance, inFrance } from '../../common/franceTime';
import type { ServiceKind } from '../../common/services';
import type { WorkingHours } from '../workinghours/useWorkingHours';
import { fromMinutes, halfHours, periodsOf, toMinutes } from '../workinghours/workingHours';
import type { Appointment, AppointmentDetails } from './useAppointments';
import { addMinutes, atTime, toIsoDate, toIsoTime } from '../../common/week';

/** The fields of the form, as typed or chosen. */
export interface AppointmentFormValues {
  /** The customer chosen in the suggestions, or undefined while none is. */
  customerId: string | undefined;
  /** The text of the customer field. */
  customerSearch: string;
  /** What the appointment is for, in the order of SERVICE_KINDS. */
  services: readonly ServiceKind[];
  /** "2026-12-07" */
  date: string;
  /** "09:30" */
  start: string;
  end: string;
  notes: string;
}

export const MAX_NOTES_LENGTH = 2000;

/** The latest end of an appointment that starts outside the working hours: it ends on the day it starts. */
const LAST_END_OF_DAY = '23:30';

/**
 * The times a start can be: every half hour of the morning and of the afternoon but their ends, and the current one,
 * so that an older time stays shown. None until the working hours are known.
 */
export function startOptions(hours: WorkingHours | undefined, current: string): string[] {
  const starts =
    hours === undefined
      ? []
      : periodsOf(hours).flatMap((period) =>
          halfHours(fromMinutes(period.start), fromMinutes(period.end)).slice(0, -1),
        );
  return withCurrent(starts, current);
}

/** The times an end can be: those after the start, within its period, and the current one. */
export function endOptions(hours: WorkingHours | undefined, start: string, current: string): string[] {
  return start === '' ? [] : withCurrent(endsAfter(hours, start), current);
}

/**
 * The ends after the start, until the end of its period, so that an appointment never spans the break; until the end of
 * the day for a start outside the working hours, such as an appointment scheduled before they changed.
 */
function endsAfter(hours: WorkingHours | undefined, start: string): string[] {
  if (atTime('2000-01-01', start) === null) {
    return [];
  }
  const minutes = toMinutes(start);
  const period =
    hours === undefined ? undefined : periodsOf(hours).find(({ start: from, end }) => minutes >= from && minutes < end);
  return halfHours(start, period === undefined ? LAST_END_OF_DAY : fromMinutes(period.end)).slice(1);
}

function withCurrent(times: string[], current: string): string[] {
  return current === '' || times.includes(current) ? times : [...times, current].sort();
}

/** Why a field is not valid: the key of its message in `appointments.form.error`. */
export type AppointmentFieldError =
  'customerMissing' | 'servicesMissing' | 'dateMissing' | 'startMissing' | 'endMissing' | 'endNotAfterStart';

export type AppointmentFormErrors = Partial<
  Record<'customer' | 'services' | 'date' | 'start' | 'end', AppointmentFieldError>
>;

/** An empty form, on the given day, for a chimney sweeping, with the customer chosen if given. */
export function emptyForm(
  date: Date,
  customer?: { id: string; label: string },
  start = '',
  end = '',
): AppointmentFormValues {
  return {
    customerId: customer?.id,
    customerSearch: customer?.label ?? '',
    services: ['chimney-sweeping'],
    date: toIsoDate(date),
    start,
    end,
    notes: '',
  };
}

/** The form of an appointment to change. */
export function formValues(appointment: Appointment, customerLabel: string): AppointmentFormValues {
  const startsAt = inFrance(appointment.startsAt);
  return {
    customerId: appointment.customer.id,
    customerSearch: customerLabel,
    services: appointment.services,
    date: toIsoDate(startsAt),
    start: toIsoTime(startsAt),
    end: toIsoTime(addMinutes(startsAt, appointment.durationMinutes)),
    notes: appointment.notes ?? '',
  };
}

/** How long the appointment lasts, in minutes, or null while the times do not give a positive duration. */
export function durationMinutes(values: Pick<AppointmentFormValues, 'date' | 'start' | 'end'>): number | null {
  const startsAt = atTime(values.date, values.start);
  const endsAt = atTime(values.date, values.end);
  if (startsAt === null || endsAt === null) {
    return null;
  }
  const minutes = Math.round((fromFrance(endsAt).getTime() - fromFrance(startsAt).getTime()) / 60_000);
  return minutes > 0 ? minutes : null;
}

/**
 * The end proposed once the start is chosen: once the time that the services take has gone by, or at the end of the
 * period when it comes first.
 */
export function proposedEnd(hours: WorkingHours | undefined, start: string, servicesMinutes: number): string {
  const ends = endsAfter(hours, start);
  return ends.findLast((end) => toMinutes(end) <= toMinutes(start) + servicesMinutes) ?? '';
}

/** The end once the start or the services change: the one chosen if it still can end the appointment, or the one proposed. */
export function endAfter(
  hours: WorkingHours | undefined,
  start: string,
  servicesMinutes: number,
  chosenEnd: string | undefined,
): string {
  return chosenEnd !== undefined && endsAfter(hours, start).includes(chosenEnd)
    ? chosenEnd
    : proposedEnd(hours, start, servicesMinutes);
}

export function validateAppointment(values: AppointmentFormValues): AppointmentFormErrors {
  const errors: AppointmentFormErrors = {};
  if (values.customerId === undefined) {
    errors.customer = 'customerMissing';
  }
  if (values.services.length === 0) {
    errors.services = 'servicesMissing';
  }
  if (atTime(values.date, '00:00') === null) {
    errors.date = 'dateMissing';
  }
  if (atTime('2000-01-01', values.start) === null) {
    errors.start = 'startMissing';
  }
  if (atTime('2000-01-01', values.end) === null) {
    errors.end = 'endMissing';
  } else if (errors.date === undefined && errors.start === undefined && durationMinutes(values) === null) {
    errors.end = 'endNotAfterStart';
  }
  return errors;
}

/** The details to send, from a valid form. */
export function appointmentDetails(values: AppointmentFormValues): AppointmentDetails {
  const startsAt = atTime(values.date, values.start);
  const duration = durationMinutes(values);
  if (values.customerId === undefined || startsAt === null || duration === null) {
    throw new Error('The appointment form is not valid');
  }
  const notes = values.notes.trim();
  return {
    customerId: values.customerId,
    startsAt: fromFrance(startsAt).toISOString(),
    durationMinutes: duration,
    services: [...values.services],
    ...(notes === '' ? {} : { notes }),
  };
}

/** Whether the appointment has not started yet: its customer still waits for it. */
export function isUpcoming({ startsAt }: Pick<Appointment, 'startsAt'>): boolean {
  return new Date(startsAt) > new Date();
}

/**
 * Whether saving the details moves an upcoming appointment to another upcoming time, for the same customer, who is then
 * told of it. The back end has the same rule (AppointmentEmailRequests).
 */
export function movesVisit(appointment: Appointment, details: AppointmentDetails): boolean {
  return (
    details.customerId === appointment.customer.id &&
    new Date(details.startsAt).getTime() !== new Date(appointment.startsAt).getTime() &&
    isUpcoming(appointment) &&
    isUpcoming(details)
  );
}

export function isChanged(values: AppointmentFormValues, initial: AppointmentFormValues): boolean {
  return (Object.keys(values) as (keyof AppointmentFormValues)[]).some(
    (key) => String(values[key]) !== String(initial[key]),
  );
}
