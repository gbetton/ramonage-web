import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type WorkingHours = components['schemas']['WorkingHours'];

export const WORKING_HOURS_QUERY_KEY = ['working-hours'];

/** The morning and the afternoon in which the appointments are scheduled. */
export function useWorkingHours() {
  return useQuery({
    queryKey: WORKING_HOURS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/working-hours');
      if (!response.ok || data === undefined) {
        throw new Error(`Working hours request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** The back end refused the working hours. */
export class InvalidWorkingHoursError extends Error {
  constructor() {
    super('The working hours were refused');
  }
}

export function useChangeWorkingHours() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (hours: WorkingHours) => {
      const { data, response } = await apiClient.PUT('/working-hours', { body: hours });
      if (response.status === 400) {
        throw new InvalidWorkingHoursError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the working hours failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(WORKING_HOURS_QUERY_KEY, saved);
    },
  });
}
