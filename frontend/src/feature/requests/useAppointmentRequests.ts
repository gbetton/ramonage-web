import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type WaitingAppointmentRequest = components['schemas']['WaitingAppointmentRequest'];
export type RequestedSlot = components['schemas']['RequestedSlot'];

export const APPOINTMENT_REQUESTS_QUERY_KEY = ['appointment-requests'];

/** The appointment requests that wait for an answer, the oldest first. */
export function useAppointmentRequests() {
  return useQuery({
    queryKey: APPOINTMENT_REQUESTS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/appointment-requests');
      if (!response.ok || data === undefined) {
        throw new Error(`Appointment requests request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** The first slot of the request that can still be given, by its place from 0, or -1 without any. */
export function firstFreeSlot({ slots }: Pick<WaitingAppointmentRequest, 'slots'>): number {
  return slots.findIndex(({ state }) => state === 'free');
}
