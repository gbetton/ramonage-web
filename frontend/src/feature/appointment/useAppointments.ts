import { type QueryClient, useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { CUSTOMERS_QUERY_KEY } from '../customer/useCustomers';
import { addDays, toIsoDate, toOffsetDateTime } from './week';

export type Appointment = components['schemas']['Appointment'];
export type AppointmentDetails = components['schemas']['AppointmentDetails'];
export type AppointmentDate = components['schemas']['AppointmentDate'];
export type NextAppointment = components['schemas']['NextAppointment'];
export type TravelToNext = components['schemas']['TravelToNext'];

const APPOINTMENTS_QUERY_KEY = ['appointments'];

/** The agenda, and the pages of the customers, which give the next appointment of each: asked again after a change. */
function refreshAppointments(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: APPOINTMENTS_QUERY_KEY }),
    queryClient.invalidateQueries({ queryKey: [...CUSTOMERS_QUERY_KEY, 'page'] }),
  ]);
}

/** The appointments from [from] to [to], excluded, sorted by start. */
async function listAppointments(from: Date, to: Date): Promise<Appointment[]> {
  const { data, response } = await apiClient.GET('/appointments', {
    params: { query: { from: toOffsetDateTime(from), to: toOffsetDateTime(to) } },
  });
  if (!response.ok || data === undefined) {
    throw new Error(`Appointments request failed with HTTP ${String(response.status)}`);
  }
  return data;
}

/** The appointments of the week that starts on the given Monday, Sunday included, sorted by start. */
export function useAppointments(monday: Date) {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, toIsoDate(monday)],
    queryFn: () => listAppointments(monday, addDays(monday, 7)),
  });
}

/** The road from each appointment of [from] to [to], excluded, to the next one of its day, when known. */
async function listTravelsToNext(from: Date, to: Date): Promise<TravelToNext[]> {
  const { data, response } = await apiClient.GET('/appointments/travels', {
    params: { query: { from: toOffsetDateTime(from), to: toOffsetDateTime(to) } },
  });
  if (!response.ok || data === undefined) {
    throw new Error(`Travels request failed with HTTP ${String(response.status)}`);
  }
  return data;
}

/**
 * The road from each appointment of the week that starts on the given Monday to the next one of its day, by
 * appointment id: none for the last of the day, nor when the road is not known. Asked again after every change of
 * an appointment, as the next one of a day may change.
 */
export function useTravelsToNext(monday: Date) {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'travels', toIsoDate(monday)],
    queryFn: () => listTravelsToNext(monday, addDays(monday, 7)),
    select: (travels) => new Map(travels.map((travel) => [travel.appointmentId, travel])),
  });
}

/** The query of the appointments of the month that starts on the given first day. */
function monthQuery(firstDay: Date) {
  return {
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'month', toIsoDate(firstDay)],
    queryFn: () => listAppointments(firstDay, new Date(firstDay.getFullYear(), firstDay.getMonth() + 1, 1)),
  };
}

/** The appointments of the month that starts on the given first day, sorted by start. */
export function useAppointmentsOfMonth(firstDay: Date) {
  return useQuery(monthQuery(firstDay));
}

/**
 * The appointments of the months from the one of [from] to the one of the day before [to], sorted by start: asked a
 * month at a time, as the back end answers at most 31 days, and shared with the calendar of those months.
 */
export function useAppointmentsOfMonths(from: Date, to: Date) {
  const months: Date[] = [];
  for (let month = new Date(from.getFullYear(), from.getMonth(), 1); month < to;) {
    months.push(month);
    month = new Date(month.getFullYear(), month.getMonth() + 1, 1);
  }
  return useQueries({
    queries: months.map(monthQuery),
    combine: (results) => {
      const isSuccess = results.every((result) => result.isSuccess);
      return { data: isSuccess ? results.flatMap((result) => result.data) : undefined };
    },
  });
}

/** The next and the most recent appointment of a customer; refreshed with the agenda, after each change. */
export function useAppointmentDates(customerId: string) {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'dates', customerId],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers/{id}/appointment-dates', {
        params: { path: { id: customerId } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Appointment dates request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/**
 * The next appointment of each customer that has one, by customer; refreshed with the agenda, after each change.
 */
export function useNextAppointments() {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'next'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers/next-appointments');
      if (!response.ok || data === undefined) {
        throw new Error(`Next appointments request failed with HTTP ${String(response.status)}`);
      }
      return new Map(data.map((next) => [next.customerId, next.appointment]));
    },
  });
}

/** There is no such customer, or it was deleted. */
export class UnknownCustomerError extends Error {
  constructor() {
    super('There is no such customer');
    this.name = 'UnknownCustomerError';
  }
}

/** The appointments of a customer, past and upcoming, the most recent first. */
export function useCustomerAppointments(customerId: string) {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'customer', customerId],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers/{id}/appointments', {
        params: { path: { id: customerId } },
      });
      if (response.status === 404) {
        throw new UnknownCustomerError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Customer appointments request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** The slot of the appointment is already taken by another one. */
export class AppointmentConflictError extends Error {
  constructor() {
    super('The appointment overlaps another one');
    this.name = 'AppointmentConflictError';
  }
}

/** Adds an appointment, or changes the one with the given id, and returns it once the agenda is up to date. */
export function useSaveAppointment() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, details }: { id: string | undefined; details: AppointmentDetails }) => {
      const { data, response } =
        id === undefined
          ? await apiClient.POST('/appointments', { body: details })
          : await apiClient.PUT('/appointments/{id}', { params: { path: { id } }, body: details });
      if (response.status === 409) {
        throw new AppointmentConflictError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Saving an appointment failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: () => refreshAppointments(queryClient),
  });
}

export function useDeleteAppointment() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      const { response } = await apiClient.DELETE('/appointments/{id}', { params: { path: { id } } });
      // 404: somebody else deleted it already, which is what was asked.
      if (!response.ok && response.status !== 404) {
        throw new Error(`Deleting an appointment failed with HTTP ${String(response.status)}`);
      }
    },
    onSettled: () => refreshAppointments(queryClient),
  });
}
