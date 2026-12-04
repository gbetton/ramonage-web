import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

export const CURRENT_ADMIN_QUERY_KEY = ['current-admin'];

/** The signed-in administrator, or null when nobody is signed in. */
export function useCurrentAdmin() {
  return useQuery({
    queryKey: CURRENT_ADMIN_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/me');
      if (response.status === 401) {
        return null;
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Current admin request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}
