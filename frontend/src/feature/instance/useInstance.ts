import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

/** The instance this back end serves: test or production. */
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
    // It never changes while the app runs.
    staleTime: Infinity,
  });
}
