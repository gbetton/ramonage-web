import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import type { HistoryQuery } from './historyFilters';

export type HistoryEntry = components['schemas']['HistoryEntry'];

/** The changes reach Google in the background: the page asks again regularly, to show them as they go. */
const REFRESH_MS = 10_000;

/**
 * The latest changes to the customers and the appointments that the query keeps, the latest first. While other
 * filters are asked for, the list of the previous ones stays.
 */
export function useHistory(query: HistoryQuery) {
  return useQuery({
    queryKey: ['history', query],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/history', { params: { query } });
      if (!response.ok || data === undefined) {
        throw new Error(`History request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    placeholderData: keepPreviousData,
    refetchInterval: REFRESH_MS,
  });
}

/** Sends again an appointment that did not reach Google Calendar; the history then tells what became of it. */
export function useRetryCalendarSync() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (appointmentId: string) => {
      const { response } = await apiClient.POST('/appointments/{id}/calendar-sync', {
        params: { path: { id: appointmentId } },
      });
      // 404: sent since, with nothing left to make up for; the history shows it once asked again.
      if (!response.ok && response.status !== 404) {
        throw new Error(`Sending the appointment again failed with HTTP ${String(response.status)}`);
      }
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['history'] }),
  });
}

/** The customers and administrators named in the history, for the filters to suggest; asked only when shown. */
export function useHistorySuggestions(enabled: boolean) {
  return useQuery({
    queryKey: ['history', 'suggestions'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/history/suggestions');
      if (!response.ok || data === undefined) {
        throw new Error(`History suggestions request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    enabled,
  });
}
