import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type CustomerNearness = components['schemas']['CustomerNearness'];

const CUSTOMER_NEARNESS_QUERY_KEY = ['customer-nearness'];

/** How near another appointment a slot is offered to the customers, for the whole instance. */
export function useCustomerNearness() {
  return useQuery({
    queryKey: CUSTOMER_NEARNESS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customer-nearness');
      if (!response.ok || data === undefined) {
        throw new Error(`Customer nearness request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

export function useChangeCustomerNearness() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (nearness: CustomerNearness) => {
      const { data, response } = await apiClient.PUT('/customer-nearness', { body: nearness });
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the customer nearness failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(CUSTOMER_NEARNESS_QUERY_KEY, saved);
    },
  });
}
