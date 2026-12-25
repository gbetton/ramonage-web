import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

/** The callback requests to handle, the oldest first. */
export function useCallbackRequests() {
  return useQuery({
    queryKey: ['callback-requests'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/callback-requests');
      if (!response.ok || data === undefined) {
        throw new Error(`Callback requests request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}
