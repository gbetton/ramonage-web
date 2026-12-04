import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type Customer = components['schemas']['Customer'];
export type CustomerDetails = components['schemas']['CustomerDetails'];

export const CUSTOMERS_QUERY_KEY = ['customers'];

/** Every customer, sorted by last name, then first name. */
export function useCustomers() {
  return useQuery({
    queryKey: CUSTOMERS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers');
      if (!response.ok || data === undefined) {
        throw new Error(`Customers request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** Adds a customer, or changes the one with the given id, and returns it once the list is up to date. */
export function useSaveCustomer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, details }: { id: string | undefined; details: CustomerDetails }) => {
      const { data, response } =
        id === undefined
          ? await apiClient.POST('/customers', { body: details })
          : await apiClient.PUT('/customers/{id}', { params: { path: { id } }, body: details });
      if (!response.ok || data === undefined) {
        throw new Error(`Saving a customer failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    // Waits for the new list, so that the customer is there once the form closes.
    onSuccess: () => queryClient.invalidateQueries({ queryKey: CUSTOMERS_QUERY_KEY }),
  });
}

export function useDeleteCustomer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      const { response } = await apiClient.DELETE('/customers/{id}', { params: { path: { id } } });
      // 404: somebody else deleted it already, which is what was asked.
      if (!response.ok && response.status !== 404) {
        throw new Error(`Deleting a customer failed with HTTP ${String(response.status)}`);
      }
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: CUSTOMERS_QUERY_KEY }),
  });
}
