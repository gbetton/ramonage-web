import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

export const WAITING_COUNTS_QUERY_KEY = ['waiting-counts'];

const NOT_KNOWN = { callbackRequests: 0, appointmentRequests: 0 };

/**
 * How many appointment requests, and how many callback requests, wait for the administrators: 0 while it is not known,
 * before the first answer or after a failure.
 */
export function useWaitingCounts() {
  const { data, isError } = useQuery({
    queryKey: WAITING_COUNTS_QUERY_KEY,
    queryFn: async () => {
      const { data: counts, response } = await apiClient.GET('/waiting-counts');
      if (!response.ok || counts === undefined) {
        throw new Error(`Waiting counts request failed with HTTP ${String(response.status)}`);
      }
      return counts;
    },
  });
  return isError || data === undefined ? NOT_KNOWN : data;
}
