import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

/** The instance (test or production) the back end serves; it never changes while the page is open. */
export function useInstance() {
  return useQuery({
    queryKey: ['instance'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/instance');
      if (!response.ok || data === undefined) {
        throw new Error(`Instance request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    staleTime: Infinity,
  });
}
