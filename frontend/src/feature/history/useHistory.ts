import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import type { HistoryQuery } from './historyFilters';

export type HistoryEntry = components['schemas']['HistoryEntry'];

/** The changes reach Google Contacts in the background: the page asks again regularly, to show them as they go. */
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
