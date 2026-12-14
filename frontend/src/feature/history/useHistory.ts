import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type HistoryEntry = components['schemas']['HistoryEntry'];

/** The changes reach Google Contacts in the background: the page asks again regularly, to show them as they go. */
const REFRESH_MS = 10_000;

/** The latest changes to the customers and the appointments, the latest first. */
export function useHistory() {
  return useQuery({
    queryKey: ['history'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/history');
      if (!response.ok || data === undefined) {
        throw new Error(`History request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    refetchInterval: REFRESH_MS,
  });
}
