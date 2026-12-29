import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { SESSION_QUERY_KEY } from '../auth/useSession';

export type SpaceCustomer = components['schemas']['SpaceCustomer'];

export const SPACE_CUSTOMER_QUERY_KEY = ['space-customer'];

/** The signed-in customer, as their space shows them. */
export function useSpaceCustomer() {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: SPACE_CUSTOMER_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customer-space/me');
      if (response.status === 401) {
        // The session has ended: once the page learns it, it leads to the sign-in.
        await queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY });
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Customer request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    // Never kept for the next customer who signs in on the same browser.
    gcTime: 0,
  });
}
