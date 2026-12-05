import { FIRST_HOUR, LAST_HOUR } from './agendaLayout';
import type { Appointment, AppointmentDetails } from './useAppointments';
import { addMinutes, atTime, toIsoDate, toIsoTime } from './week';

/** The fields of the form, as typed or chosen. */
export interface AppointmentFormValues {
  /** The customer chosen in the suggestions, or undefined while none is. */
  customerId: string | undefined;
  /** The text of the customer field. */
  customerSearch: string;
  /** "2026-12-07" */
  date: string;
  /** "09:30" */
  start: string;
  end: string;
  notes: string;
}

export const MAX_NOTES_LENGTH = 2000;

const SLOT_MINUTES = 30;

/** The times that can be chosen, every 30 minutes of the agenda's hours: "08:00", "08:30"… "19:00". */
export const SLOTS: readonly string[] = Array.from({ length: (LAST_HOUR - FIRST_HOUR) * 2 + 1 }, (_, index) =>
  toIsoTime(new Date(2000, 0, 1, FIRST_HOUR, index * SLOT_MINUTES)),
);

const LAST_SLOT = SLOTS[SLOTS.length - 1] ?? '';

/** The times a start can be: every slot but the last, and the current one, so that an older time stays shown. */
export function startOptions(current: string): string[] {
  return withCurrent(SLOTS.slice(0, -1), current);
}

/** The times an end can be: the slots after the start, and the current one. */
export function endOptions(start: string, current: string): string[] {
  return start === ''
    ? []
    : withCurrent(
        SLOTS.filter((time) => time > start),
        current,
      );
}

function withCurrent(times: string[], current: string): string[] {
  return current === '' || times.includes(current) ? times : [...times, current].sort();
}

/** Why a field is not valid: the key of its message in `appointments.form.error`. */
export type AppointmentFieldError =
  'customerMissing' | 'dateMissing' | 'startMissing' | 'endMissing' | 'endNotAfterStart';

export type AppointmentFormErrors = Partial<Record<'customer' | 'date' | 'start' | 'end', AppointmentFieldError>>;

/** An empty form, on the given day, with the customer chosen if given. */
export function emptyForm(date: Date, customer?: { id: string; label: string }): AppointmentFormValues {
  return {
    customerId: customer?.id,
    customerSearch: customer?.label ?? '',
    date: toIsoDate(date),
    start: '',
    end: '',
    notes: '',
  };
}

/** The form of an appointment to change. */
export function formValues(appointment: Appointment, customerLabel: string): AppointmentFormValues {
  const startsAt = new Date(appointment.startsAt);
  return {
    customerId: appointment.customer.id,
    customerSearch: customerLabel,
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
  const minutes = Math.round((endsAt.getTime() - startsAt.getTime()) / 60_000);
  return minutes > 0 ? minutes : null;
}

/** The end proposed once the start is chosen: an hour later, the usual length of a visit, or the last slot. */
export function proposedEnd(start: string): string {
  const startsAt = atTime('2000-01-01', start);
  if (startsAt === null) {
    return '';
  }
  const end = [60, SLOT_MINUTES]
    .map((minutes) => addMinutes(startsAt, minutes))
    .find((endsAt) => endsAt.getDate() === startsAt.getDate() && toIsoTime(endsAt) <= LAST_SLOT);
  return end === undefined ? '' : toIsoTime(end);
}

/** The end once the start changes: the one chosen if still after the start, or the one proposed. */
export function endAfter(start: string, end: string, endChosen: boolean): string {
  return endChosen && end > start ? end : proposedEnd(start);
}

export function validateAppointment(values: AppointmentFormValues): AppointmentFormErrors {
  const errors: AppointmentFormErrors = {};
  if (values.customerId === undefined) {
    errors.customer = 'customerMissing';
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
    startsAt: startsAt.toISOString(),
    durationMinutes: duration,
    ...(notes === '' ? {} : { notes }),
  };
}

export function isChanged(values: AppointmentFormValues, initial: AppointmentFormValues): boolean {
  return (Object.keys(values) as (keyof AppointmentFormValues)[]).some((key) => values[key] !== initial[key]);
}
