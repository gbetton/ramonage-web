import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type ContactSync = components['schemas']['ContactSync'];

/** The changes are sent in the background: the page asks again regularly, to show them as they go. */
const REFRESH_MS = 10_000;

/** The Google account of the instance, whether it is connected, and when a change last reached it. */
export function useContactSync() {
  return useQuery({
    queryKey: ['contact-sync'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/contact-sync');
      if (!response.ok || data === undefined) {
        throw new Error(`Contact sync request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    refetchInterval: REFRESH_MS,
  });
}
