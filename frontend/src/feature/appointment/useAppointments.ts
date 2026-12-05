import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { addDays, toIsoDate, toOffsetDateTime } from './week';

export type Appointment = components['schemas']['Appointment'];
export type AppointmentDetails = components['schemas']['AppointmentDetails'];
export type AppointmentDate = components['schemas']['AppointmentDate'];

const APPOINTMENTS_QUERY_KEY = ['appointments'];

/** The appointments of the week that starts on the given Monday, Sunday included, sorted by start. */
export function useAppointments(monday: Date) {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, toIsoDate(monday)],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/appointments', {
        params: { query: { from: toOffsetDateTime(monday), to: toOffsetDateTime(addDays(monday, 7)) } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Appointments request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** The appointments of the month that starts on the given first day, sorted by start. */
export function useAppointmentsOfMonth(firstDay: Date) {
  return useQuery({
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'month', toIsoDate(firstDay)],
    queryFn: async () => {
      const nextMonth = new Date(firstDay.getFullYear(), firstDay.getMonth() + 1, 1);
      const { data, response } = await apiClient.GET('/appointments', {
        params: { query: { from: toOffsetDateTime(firstDay), to: toOffsetDateTime(nextMonth) } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Appointments request failed with HTTP ${String(response.status)}`);
      }
      return data;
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
    onSuccess: () => queryClient.invalidateQueries({ queryKey: APPOINTMENTS_QUERY_KEY }),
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
    onSettled: () => queryClient.invalidateQueries({ queryKey: APPOINTMENTS_QUERY_KEY }),
  });
}
