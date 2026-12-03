import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

export function useStatus() {
  return useQuery({
    queryKey: ['status'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/status');
      if (!response.ok || data === undefined) {
        throw new Error(`Status request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}
